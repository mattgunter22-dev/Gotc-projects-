package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.GotBattleEngine
import com.example.model.MainTroop
import com.example.model.PlayerStatProfile
import com.example.model.StatScreenshotArea
import com.example.ui.components.WarFormatters
import com.example.ui.i18n.LocalWarStrings
import com.example.ui.theme.LocalWarLedgerColors
import com.example.ui.theme.StatNumberLarge
import com.example.ui.viewmodel.ScanUiState
import com.example.ui.viewmodel.StatFormState

@Composable
fun SubmitStatsScreen(
    teamId: String,
    defaultTag: String,
    formState: StatFormState,
    scanState: ScanUiState,
    isSaving: Boolean,
    myExistingProfile: PlayerStatProfile?,
    onUpdateForm: ((StatFormState) -> StatFormState) -> Unit,
    onPickAreaScreenshots: (StatScreenshotArea, List<Uri>) -> Unit,
    onSetSingleSlotScreenshot: (StatScreenshotArea, Int, Uri?) -> Unit,
    onScanArea: (StatScreenshotArea) -> Unit,
    onScanAllAreas: () -> Unit,
    onPasteImport: (text: String, useAi: Boolean) -> Unit,
    onLoadExistingProfile: (PlayerStatProfile) -> Unit,
    onResetForm: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalWarLedgerColors.current
    val strings = LocalWarStrings.current

    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteBuffer by remember { mutableStateOf("") }

    // Track which area or single slot initiated the zero-permission Android Photo Picker
    var pendingMultiArea by remember { mutableStateOf<StatScreenshotArea?>(null) }
    var pendingSingleTarget by remember { mutableStateOf<Pair<StatScreenshotArea, Int>?>(null) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        val area = pendingMultiArea
        pendingMultiArea = null
        if (area != null && uris.isNotEmpty()) {
            onPickAreaScreenshots(area, uris)
        }
    }

    val singlePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = pendingSingleTarget
        pendingSingleTarget = null
        if (target != null && uri != null) {
            onSetSingleSlotScreenshot(target.first, target.second, uri)
        }
    }

    val livePreview = remember(formState, teamId) {
        GotBattleEngine.calculate(formState.toProfile(teamId))
    }
    val troopLabel = formState.mainTroop.displayName
    val isScanning = scanState is ScanUiState.Scanning

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Screenshot Checklist & Scan Hub (3 SS per Area = 9 Total)
            item(key = "verification_hub") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (formState.editingMemberId != null) {
                                        "${strings.update} — ${strings.statSubmissionTitle}"
                                    } else {
                                        strings.statSubmissionTitle
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = strings.attachThreeSsHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (formState.editingMemberId != null) {
                                TextButton(onClick = onResetForm) {
                                    Text("New Entry")
                                }
                            } else if (myExistingProfile != null) {
                                TextButton(
                                    onClick = { onLoadExistingProfile(myExistingProfile) },
                                    modifier = Modifier.testTag("load_my_stats_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Load Mine")
                                }
                            }
                        }

                        // 3-Area Screenshot Progress Strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AreaProgressBadge(
                                label = "1. Capacities",
                                count = formState.capacitySsCount,
                                modifier = Modifier.weight(1f)
                            )
                            AreaProgressBadge(
                                label = "2. Attack",
                                count = formState.attackSsCount,
                                modifier = Modifier.weight(1f)
                            )
                            AreaProgressBadge(
                                label = "3. Defense",
                                count = formState.defenseSsCount,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onScanAllAreas,
                                enabled = !isScanning && formState.totalScreenshotsAttached > 0,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .heightIn(min = 48.dp)
                                    .testTag("scan_all_areas_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("${strings.scanAllAreas} (${formState.totalScreenshotsAttached}/9)", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showPasteDialog = true },
                                enabled = !isScanning,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("paste_stats_button")
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Paste Text", maxLines = 1)
                            }
                        }

                        ScanStatusBanner(scanState = scanState)
                    }
                }
            }

            // Live Calculated March & Defense Power Preview Strip
            item(key = "live_power_preview") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = ext.amberBg.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, ext.amberFg.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Live Attack & Defense Power",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.amberFg
                            )
                            Text(
                                text = "PvP March ${WarFormatters.integer(livePreview.effectivePvpMarchSize)} • Atk ${WarFormatters.percent(livePreview.stackedMarchingAttack)} • Def ${WarFormatters.percent(livePreview.stackedDefendingDefense)} (${WarFormatters.compact(livePreview.defendingEffectivePower)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = WarFormatters.compact(livePreview.effectiveMarchPower),
                            style = StatNumberLarge,
                            color = ext.amberFg
                        )
                    }
                }
            }

            // Player Identity & Main Troop Selection
            item(key = "player_identity") {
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
                            text = "Player & Main Troop Focus",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MainTroop.entries.forEach { troop ->
                                FilterChip(
                                    selected = formState.mainTroop == troop,
                                    onClick = { onUpdateForm { it.copy(mainTroop = troop) } },
                                    label = { Text(troop.displayName) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("select_troop_${troop.name.lowercase()}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(8, 9, 10, 11, 12).forEach { tier ->
                                FilterChip(
                                    selected = formState.troopTier == tier,
                                    onClick = { onUpdateForm { it.copy(troopTier = tier) } },
                                    label = { Text("T$tier") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = formState.playerName,
                            onValueChange = { v -> onUpdateForm { it.copy(playerName = v.take(60)) } },
                            label = { Text("In-Game Player Name *") },
                            placeholder = { Text("e.g. DIXIE NƠŘMÚS") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("submit_player_name_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            NumericField(
                                label = "Keep Level",
                                value = formState.keepLevel,
                                onValueChange = { v -> onUpdateForm { it.copy(keepLevel = v) } },
                                isDecimal = false,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = formState.allegianceTag,
                                onValueChange = { v -> onUpdateForm { it.copy(allegianceTag = v.uppercase().take(12)) } },
                                label = { Text("Tag") },
                                placeholder = { Text(defaultTag.ifBlank { "OMEN" }) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            NumericField(
                                label = "Total Account Power",
                                value = formState.accountPower,
                                onValueChange = { v -> onUpdateForm { it.copy(accountPower = v) } },
                                isDecimal = false,
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = formState.loadoutNote,
                                onValueChange = { v -> onUpdateForm { it.copy(loadoutNote = v.take(120)) } },
                                label = { Text("Gear / Dragon Note") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // =========================================================================
            // AREA 1: MARCH SIZE, RALLY CAPACITY & REINFORCEMENT CAPACITY (3 SS REQ)
            // =========================================================================
            item(key = "area_1_capacities") {
                StatAreaCard(
                    area = StatScreenshotArea.CAPACITIES,
                    areaNumber = "AREA 1",
                    title = strings.areaCapacitiesTitle,
                    subtitle = "Submit 3 screenshots: (1) March Size, (2) Rally Capacity, (3) Reinforcement Capacity.",
                    icon = Icons.Rounded.Groups,
                    accentBg = MaterialTheme.colorScheme.primaryContainer,
                    accentFg = MaterialTheme.colorScheme.onPrimaryContainer,
                    screenshots = formState.capacityScreenshots,
                    isScanning = isScanning,
                    onPickThree = {
                        pendingMultiArea = StatScreenshotArea.CAPACITIES
                        multiPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickSingleSlot = { slotIdx ->
                        pendingSingleTarget = StatScreenshotArea.CAPACITIES to slotIdx
                        singlePhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onClearSlot = { slotIdx ->
                        onSetSingleSlotScreenshot(StatScreenshotArea.CAPACITIES, slotIdx, null)
                    },
                    onScanThisArea = { onScanArea(StatScreenshotArea.CAPACITIES) }
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumericField(
                            label = "Rally Capacity",
                            value = formState.rallyCapacity,
                            onValueChange = { v -> onUpdateForm { it.copy(rallyCapacity = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Reinforce Capacity",
                            value = formState.reinforcementCapacity,
                            onValueChange = { v -> onUpdateForm { it.copy(reinforcementCapacity = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumericField(
                            label = "March Size (Base)",
                            value = formState.marchSize,
                            onValueChange = { v -> onUpdateForm { it.copy(marchSize = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(1.3f)
                        )
                        NumericField(
                            label = "Max March %",
                            value = formState.percentMaxMarchSize,
                            onValueChange = { v -> onUpdateForm { it.copy(percentMaxMarchSize = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumericField(
                            label = "Single March vs. Player",
                            value = formState.singleMarchSizeVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(singleMarchSizeVsPlayer = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "vs. Player Owned SoP",
                            value = formState.marchSizeVsPlayerOwnedSop,
                            onValueChange = { v -> onUpdateForm { it.copy(marchSizeVsPlayerOwnedSop = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumericField(
                            label = "vs. Seats of Power",
                            value = formState.marchSizeVsSop,
                            onValueChange = { v -> onUpdateForm { it.copy(marchSizeVsSop = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "March Slots",
                            value = formState.marchSlots,
                            onValueChange = { v -> onUpdateForm { it.copy(marchSlots = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumericField(
                            label = "Reinforcing SoP",
                            value = formState.marchSizeReinforcingSop,
                            onValueChange = { v -> onUpdateForm { it.copy(marchSizeReinforcingSop = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Reinforcing Own SoP",
                            value = formState.marchSizeReinforcingOwnSop,
                            onValueChange = { v -> onUpdateForm { it.copy(marchSizeReinforcingOwnSop = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    NumericField(
                        label = "March Size vs. Strategic Terrain",
                        value = formState.marchSizeVsStrategicTerrain,
                        onValueChange = { v -> onUpdateForm { it.copy(marchSizeVsStrategicTerrain = v) } },
                        isDecimal = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // =========================================================================
            // AREA 2: ALL ATTACK & OFFENSIVE COMBAT STATS — ATK / DEF / HP (3 SS REQ)
            // Base, vs. Player, While Marching, SoP Marching, Rally, Terrain, Counters
            // (Excludes ALL Creature Combat)
            // =========================================================================
            item(key = "area_2_attack") {
                StatAreaCard(
                    area = StatScreenshotArea.ATTACK,
                    areaNumber = "AREA 2",
                    title = "$troopLabel — ${strings.areaAttackTitle} (Atk / Def / HP)",
                    subtitle = "Submit 3 screenshots covering Base, vs. Player, While Marching, SoP, Rally, Terrain & Counter stats (Atk, Def & HP — no creature stats).",
                    icon = Icons.Rounded.LocalFireDepartment,
                    accentBg = ext.amberBg,
                    accentFg = ext.amberFg,
                    screenshots = formState.attackScreenshots,
                    isScanning = isScanning,
                    onPickThree = {
                        pendingMultiArea = StatScreenshotArea.ATTACK
                        multiPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickSingleSlot = { slotIdx ->
                        pendingSingleTarget = StatScreenshotArea.ATTACK to slotIdx
                        singlePhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onClearSlot = { slotIdx ->
                        onSetSingleSlotScreenshot(StatScreenshotArea.ATTACK, slotIdx, null)
                    },
                    onScanThisArea = { onScanArea(StatScreenshotArea.ATTACK) }
                ) {
                    Text(
                        text = "$troopLabel Base Combat (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Base Atk %",
                            value = formState.troopAttack,
                            onValueChange = { v -> onUpdateForm { it.copy(troopAttack = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("attack_base_input")
                        )
                        NumericField(
                            label = "Base Def %",
                            value = formState.troopDefense,
                            onValueChange = { v -> onUpdateForm { it.copy(troopDefense = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defense_base_input")
                        )
                        NumericField(
                            label = "Base HP %",
                            value = formState.troopHealth,
                            onValueChange = { v -> onUpdateForm { it.copy(troopHealth = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("health_base_input")
                        )
                    }

                    Text(
                        text = "$troopLabel vs. Player (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Atk vs. Player",
                            value = formState.troopAttackVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(troopAttackVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("attack_vs_player_input")
                        )
                        NumericField(
                            label = "Def vs. Player",
                            value = formState.troopDefenseVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(troopDefenseVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defense_vs_player_input")
                        )
                        NumericField(
                            label = "HP vs. Player",
                            value = formState.troopHealthVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(troopHealthVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("health_vs_player_input")
                        )
                    }

                    Text(
                        text = "While Marching vs. Player (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "March Atk %",
                            value = formState.marchingAttackVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingAttackVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("attack_marching_sop_input")
                        )
                        NumericField(
                            label = "March Def %",
                            value = formState.marchingDefenseVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingDefenseVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defense_marching_player_input")
                        )
                        NumericField(
                            label = "March HP %",
                            value = formState.marchingHealthVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingHealthVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("health_marching_player_input")
                        )
                    }

                    Text(
                        text = "Attacking & Marching vs. Player at SoP (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    NumericField(
                        label = "$troopLabel Attack vs. Player at SoP %",
                        value = formState.attackVsPlayerAtSop,
                        onValueChange = { v -> onUpdateForm { it.copy(attackVsPlayerAtSop = v) } },
                        isDecimal = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("attack_vs_player_sop_input")
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "March Atk SoP",
                            value = formState.marchingAttackVsPlayerAtSop,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingAttackVsPlayerAtSop = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "March Def SoP",
                            value = formState.marchingDefenseVsPlayerAtSop,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingDefenseVsPlayerAtSop = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "March HP SoP",
                            value = formState.marchingHealthVsPlayerAtSop,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingHealthVsPlayerAtSop = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Rally Combat (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Rally Atk %",
                            value = formState.rallyAttack,
                            onValueChange = { v -> onUpdateForm { it.copy(rallyAttack = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("rally_attack_input")
                        )
                        NumericField(
                            label = "Rally Def %",
                            value = formState.rallyDefense,
                            onValueChange = { v -> onUpdateForm { it.copy(rallyDefense = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Rally HP %",
                            value = formState.rallyHealth,
                            onValueChange = { v -> onUpdateForm { it.copy(rallyHealth = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "Strategic Terrain Combat (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Terrain Atk %",
                            value = formState.attackVsStrategicTerrain,
                            onValueChange = { v -> onUpdateForm { it.copy(attackVsStrategicTerrain = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Terrain Def %",
                            value = formState.defenseVsStrategicTerrain,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsStrategicTerrain = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Terrain HP %",
                            value = formState.healthVsStrategicTerrain,
                            onValueChange = { v -> onUpdateForm { it.copy(healthVsStrategicTerrain = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Troop Matchup Counters — Attack / Defense / Health (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Atk vs. INF",
                            value = formState.attackVsInfantry,
                            onValueChange = { v -> onUpdateForm { it.copy(attackVsInfantry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Def vs. INF",
                            value = formState.defenseVsInfantry,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsInfantry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "HP vs. INF",
                            value = formState.healthVsInfantry,
                            onValueChange = { v -> onUpdateForm { it.copy(healthVsInfantry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Atk vs. RNG",
                            value = formState.attackVsRanged,
                            onValueChange = { v -> onUpdateForm { it.copy(attackVsRanged = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Def vs. RNG",
                            value = formState.defenseVsRanged,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsRanged = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "HP vs. RNG",
                            value = formState.healthVsRanged,
                            onValueChange = { v -> onUpdateForm { it.copy(healthVsRanged = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Atk vs. CAV",
                            value = formState.attackVsCavalry,
                            onValueChange = { v -> onUpdateForm { it.copy(attackVsCavalry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Def vs. CAV",
                            value = formState.defenseVsCavalry,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsCavalry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "HP vs. CAV",
                            value = formState.healthVsCavalry,
                            onValueChange = { v -> onUpdateForm { it.copy(healthVsCavalry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Atk vs. Siege",
                            value = formState.attackVsSiege,
                            onValueChange = { v -> onUpdateForm { it.copy(attackVsSiege = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Def vs. Siege",
                            value = formState.defenseVsSiege,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsSiege = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "HP vs. Siege",
                            value = formState.healthVsSiege,
                            onValueChange = { v -> onUpdateForm { it.copy(healthVsSiege = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // =========================================================================
            // AREA 3: DEFENSE, HOLDING SoP, DEFENDER & ENEMY DEBUFFS (3 SS REQ)
            // Separate Dedicated Area — All Defense/Defender/SoP Hold/Debuff Atk/Def/HP
            // =========================================================================
            item(key = "area_3_defense") {
                StatAreaCard(
                    area = StatScreenshotArea.DEFENSE,
                    areaNumber = "AREA 3",
                    title = "$troopLabel — ${strings.areaDefenseTitle}",
                    subtitle = "Submit 3 Defense screenshots: Base Defense, vs. Player, vs. Player at SoP, Keep Defender, Reinforcing SoP & Enemy Reductions (all stats here apply ONLY to Defense).",
                    icon = Icons.Rounded.Shield,
                    accentBg = ext.gainBg,
                    accentFg = ext.gainFg,
                    screenshots = formState.defenseScreenshots,
                    isScanning = isScanning,
                    onPickThree = {
                        pendingMultiArea = StatScreenshotArea.DEFENSE
                        multiPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickSingleSlot = { slotIdx ->
                        pendingSingleTarget = StatScreenshotArea.DEFENSE to slotIdx
                        singlePhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onClearSlot = { slotIdx ->
                        onSetSingleSlotScreenshot(StatScreenshotArea.DEFENSE, slotIdx, null)
                    },
                    onScanThisArea = { onScanArea(StatScreenshotArea.DEFENSE) }
                ) {
                    Text(
                        text = "Defense Gear — Base $troopLabel Stats (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Def Base Atk",
                            value = formState.defBaseAttack,
                            onValueChange = { v -> onUpdateForm { it.copy(defBaseAttack = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("def_base_attack_input")
                        )
                        NumericField(
                            label = "Def Base Def",
                            value = formState.defBaseDefense,
                            onValueChange = { v -> onUpdateForm { it.copy(defBaseDefense = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("def_base_defense_input")
                        )
                        NumericField(
                            label = "Def Base HP",
                            value = formState.defBaseHealth,
                            onValueChange = { v -> onUpdateForm { it.copy(defBaseHealth = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("def_base_health_input")
                        )
                    }

                    Text(
                        text = "Defense Gear — $troopLabel vs. Player (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Def Atk vs. P",
                            value = formState.defAttackVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(defAttackVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("def_attack_vs_player_input")
                        )
                        NumericField(
                            label = "Def Def vs. P",
                            value = formState.defDefenseVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(defDefenseVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("def_defense_vs_player_input")
                        )
                        NumericField(
                            label = "Def HP vs. P",
                            value = formState.defHealthVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(defHealthVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("def_health_vs_player_input")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Defense & Health vs. Player at SoP (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumericField(
                            label = "Def vs. Player at SoP %",
                            value = formState.defenseVsPlayerAtSop,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsPlayerAtSop = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defense_vs_player_sop_input")
                        )
                        NumericField(
                            label = "HP vs. Player at SoP %",
                            value = formState.healthVsPlayerAtSop,
                            onValueChange = { v -> onUpdateForm { it.copy(healthVsPlayerAtSop = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("health_vs_player_sop_input")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Defender Stats (Defender Attack / Defense / Health %)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Defender Attack",
                            value = formState.defenderAttack,
                            onValueChange = { v -> onUpdateForm { it.copy(defenderAttack = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defender_attack_input")
                        )
                        NumericField(
                            label = "Defender Defense",
                            value = formState.defenderDefense,
                            onValueChange = { v -> onUpdateForm { it.copy(defenderDefense = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defender_defense_input")
                        )
                        NumericField(
                            label = "Defender Health",
                            value = formState.defenderHealth,
                            onValueChange = { v -> onUpdateForm { it.copy(defenderHealth = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defender_health_input")
                        )
                    }

                    Text(
                        text = "Defending / Reinforcing Seat of Power (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "SoP Defend Atk",
                            value = formState.sopDefenderAttack,
                            onValueChange = { v -> onUpdateForm { it.copy(sopDefenderAttack = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "SoP Defend Def",
                            value = formState.sopDefenderDefense,
                            onValueChange = { v -> onUpdateForm { it.copy(sopDefenderDefense = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "SoP Defend HP",
                            value = formState.sopDefenderHealth,
                            onValueChange = { v -> onUpdateForm { it.copy(sopDefenderHealth = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Enemy Combat Reductions / Debuffs vs. Player (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Enemy Atk Red.",
                            value = formState.enemyAttackReduction,
                            onValueChange = { v -> onUpdateForm { it.copy(enemyAttackReduction = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Enemy Def Red.",
                            value = formState.enemyDefenseReduction,
                            onValueChange = { v -> onUpdateForm { it.copy(enemyDefenseReduction = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Enemy HP Red.",
                            value = formState.enemyHealthReduction,
                            onValueChange = { v -> onUpdateForm { it.copy(enemyHealthReduction = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Submit CTA with Live 3+3+3 Screenshot Verification Gate
            item(key = "submit_cta") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!formState.hasAllRequiredScreenshots) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "Required before submitting: 3 screenshots in Capacities (${formState.capacitySsCount}/3), 3 in Attack (${formState.attackSsCount}/3), and 3 in Defense (${formState.defenseSsCount}/3).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Button(
                        onClick = onSubmit,
                        enabled = !isSaving &&
                            !isScanning &&
                            formState.playerName.isNotBlank() &&
                            formState.hasAllRequiredScreenshots,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("submit_stats_save_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            val label = when {
                                !formState.hasAllRequiredScreenshots ->
                                    "Attach All 9 Screenshots (${formState.totalScreenshotsAttached}/9)"
                                formState.editingMemberId != null ->
                                    "Save Verified Update (9/9 SS)"
                                else ->
                                    "Submit Verified Stats (9/9 SS)"
                            }
                            Text(text = label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Paste GoT: Conquest Stats") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Paste stat lines copied from Discord, LINE, or notes to auto-fill numbers (you will still attach 3 screenshots per area to submit).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pasteBuffer,
                        onValueChange = { pasteBuffer = it },
                        placeholder = {
                            Text(
                                "Player: DIXIE NƠŘMÚS\nMarch Size +132,358\nRanged Attack +1317.48%\nRanged Attack While Marching vs. Player at SoP +4070.48%\nDefender Defense +1850%"
                            )
                        },
                        minLines = 6,
                        maxLines = 10,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paste_stats_text_input")
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            val text = pasteBuffer
                            showPasteDialog = false
                            onPasteImport(text, true)
                        },
                        enabled = pasteBuffer.isNotBlank()
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("AI Parse")
                    }
                    Button(
                        onClick = {
                            val text = pasteBuffer
                            showPasteDialog = false
                            onPasteImport(text, false)
                        },
                        enabled = pasteBuffer.isNotBlank(),
                        modifier = Modifier.testTag("confirm_paste_parse_button")
                    ) {
                        Text("Quick Parse")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AreaProgressBadge(
    label: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    val ext = LocalWarLedgerColors.current
    val complete = count == 3
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (complete) ext.gainBg else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (complete) ext.gainFg.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (complete) ext.gainFg else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (complete) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = ext.gainFg,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "$count/3 SS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (complete) ext.gainFg else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun StatAreaCard(
    area: StatScreenshotArea,
    areaNumber: String,
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentBg: Color,
    accentFg: Color,
    screenshots: List<Uri?>,
    isScanning: Boolean,
    onPickThree: () -> Unit,
    onPickSingleSlot: (Int) -> Unit,
    onClearSlot: (Int) -> Unit,
    onScanThisArea: () -> Unit,
    content: @Composable () -> Unit
) {
    val ext = LocalWarLedgerColors.current
    val attachedCount = screenshots.count { it != null }
    val isComplete = attachedCount == 3

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stat_area_card_${area.name.lowercase()}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isComplete) ext.gainFg.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Distinct Area Header Banner
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentBg
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentFg,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = areaNumber,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accentFg
                        )
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = if (isComplete) ext.gainBg else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "$attachedCount/3 SS",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isComplete) ext.gainFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 3 Required Screenshot Slots Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                area.slotLabels.forEachIndexed { idx, slotLabel ->
                    val uri = screenshots.getOrNull(idx)
                    ScreenshotSlotTile(
                        slotNumber = idx + 1,
                        label = slotLabel,
                        uri = uri,
                        onPick = { onPickSingleSlot(idx) },
                        onClear = { onClearSlot(idx) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ss_slot_${area.name.lowercase()}_$idx")
                    )
                }
            }

            // Quick Pick-3 & Scan Area Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPickThree,
                    enabled = !isScanning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 48.dp)
                        .testTag("pick_3_ss_${area.name.lowercase()}")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Pick 3 ${area.shortLabel} SS", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onScanThisArea,
                    enabled = !isScanning && attachedCount > 0,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .heightIn(min = 48.dp)
                        .testTag("scan_area_${area.name.lowercase()}")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Scan", maxLines = 1)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Dedicated Stat Input Fields for this Area
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun ScreenshotSlotTile(
    slotNumber: Int,
    label: String,
    uri: Uri?,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalWarLedgerColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.85f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onPick),
            shape = RoundedCornerShape(12.dp),
            color = if (uri != null) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                width = 1.dp,
                color = if (uri != null) ext.gainFg.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (uri != null) {
                    AsyncImage(
                        model = uri,
                        contentDescription = "Screenshot $slotNumber: $label",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Clear button preserving 48.dp interactive target
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove screenshot $slotNumber",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ext.gainBg.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "SS $slotNumber ✓",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.gainFg,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = "Add screenshot $slotNumber for $label",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "SS $slotNumber",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ScanStatusBanner(scanState: ScanUiState) {
    val ext = LocalWarLedgerColors.current
    when (scanState) {
        is ScanUiState.Idle -> Unit
        is ScanUiState.Scanning -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = scanState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
        is ScanUiState.Success -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = ext.gainBg
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = ext.gainFg,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = scanState.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.gainFg
                    )
                }
            }
        }
        is ScanUiState.Error -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    text = scanState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun NumericField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    isDecimal: Boolean,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            val filtered = input.filter { ch ->
                ch.isDigit() || (isDecimal && ch == '.') || ch == ','
            }.take(16)
            onValueChange(filtered)
        },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isDecimal) KeyboardType.Decimal else KeyboardType.Number
        ),
        modifier = modifier
    )
}
