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
import com.example.ui.theme.StatNumberSmall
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
                                text = "Live GoT:C Attack & Defense Preview",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.amberFg
                            )
                            Text(
                                text = "vs. Player ${WarFormatters.integer(livePreview.effectivePvpMarchSize)} • vs. SoP ${WarFormatters.integer(livePreview.effectivePlayerSopMarchSize)} • Atk ${WarFormatters.percent(livePreview.stackedMarchingAttack)} • Def ${WarFormatters.percent(livePreview.stackedDefendingDefense)}",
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
                            NumericField(
                                label = "Dragon Level",
                                value = formState.dragonLevel,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonLevel = v) } },
                                isDecimal = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("submit_dragon_level_input")
                            )
                            OutlinedTextField(
                                value = formState.allegianceTag,
                                onValueChange = { v -> onUpdateForm { it.copy(allegianceTag = v.uppercase().take(12)) } },
                                label = { Text("Tag") },
                                placeholder = { Text(defaultTag.ifBlank { "OMEN" }) },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                        }

                        // Dragon PvP Eligibility & Stat Growth Tracking Toggles
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = formState.hasDragonGear,
                                onClick = { onUpdateForm { it.copy(hasDragonGear = !it.hasDragonGear) } },
                                label = { Text("Has Dragon Gear", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dragon_gear_toggle")
                            )
                            FilterChip(
                                selected = formState.trackDragonGrowth,
                                onClick = { onUpdateForm { it.copy(trackDragonGrowth = !it.trackDragonGrowth) } },
                                label = { Text("Track Dragon Growth", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("track_dragon_growth_toggle")
                            )
                        }
                        Text(
                            text = when {
                                formState.isDragonCombatActive ->
                                    "Dragon Lv ${formState.parsedDragonLevel} + Dragon Gear: Dragon PvP stats active on Attack & Defense sheets."
                                formState.trackDragonGrowth ->
                                    "Growth Tracking enabled: Dragon PvP stats unlocked for tracking (added to PvP power at Dragon Lv 42+ with Gear)."
                                else ->
                                    "Dragon PvP Stats: N/A (requires Dragon Lv 42+ with Dragon Gear, or enable Track Dragon Growth)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (formState.isDragonCombatActive) ext.amberFg else MaterialTheme.colorScheme.onSurfaceVariant
                        )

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
                            label = "Reinforcement Capacity",
                            value = formState.reinforcementCapacity,
                            onValueChange = { v -> onUpdateForm { it.copy(reinforcementCapacity = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumericField(
                            label = "March Size",
                            value = formState.marchSize,
                            onValueChange = { v -> onUpdateForm { it.copy(marchSize = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(1.2f)
                        )
                        NumericField(
                            label = "% Increase Max March",
                            value = formState.percentMaxMarchSize,
                            onValueChange = { v -> onUpdateForm { it.copy(percentMaxMarchSize = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumericField(
                            label = "Single March Size vs. Player",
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
                            label = "March Size vs. Seats of Power",
                            value = formState.marchSizeVsSop,
                            onValueChange = { v -> onUpdateForm { it.copy(marchSizeVsSop = v) } },
                            isDecimal = false,
                            modifier = Modifier.weight(1.2f)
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
                            label = "Reinforcing Seats of Power",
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

                    // Auto-Calculated Official GoT:C March Size Breakdown (Live)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auto_march_size_summary"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Auto-Calculated GoT:C March Sizes",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            AutoMarchRow(
                                label = "March Size vs. Player",
                                value = WarFormatters.integer(livePreview.effectivePvpMarchSize)
                            )
                            AutoMarchRow(
                                label = "March Size vs. Player Owned SoP",
                                value = WarFormatters.integer(livePreview.effectivePlayerSopMarchSize)
                            )
                            AutoMarchRow(
                                label = "March Size vs. Neutral SoP",
                                value = WarFormatters.integer(livePreview.effectiveUnownedSopMarchSize)
                            )
                            AutoMarchRow(
                                label = "March Size Reinforcing Own SoP",
                                value = WarFormatters.integer(livePreview.effectiveSopReinforceSize)
                            )
                            Text(
                                text = "GoT:C Formula: (Base + Applicable Flat Bonuses) × (1 + % Increase to Max March Size)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // =========================================================================
            // AREA 2: ALL ATTACK PvP COMBAT STATS — ATK / DEF / HP (3 SS REQ)
            // Authentic GoT:C PvP wording (Excludes ALL Creature Combat)
            // =========================================================================
            item(key = "area_2_attack") {
                StatAreaCard(
                    area = StatScreenshotArea.ATTACK,
                    areaNumber = "AREA 2",
                    title = "$troopLabel — ${strings.areaAttackTitle} (PvP)",
                    subtitle = "Submit 3 Attack screenshots covering Base, vs. Player, While Marching, Seat of Power, Rally, Strategic Terrain, Counters & Dragon PvP (no creature stats).",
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
                        text = "$troopLabel Attack / Defense / Health (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.troopAttack,
                            onValueChange = { v -> onUpdateForm { it.copy(troopAttack = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("attack_base_input")
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.troopDefense,
                            onValueChange = { v -> onUpdateForm { it.copy(troopDefense = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defense_base_input")
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.troopHealth,
                            onValueChange = { v -> onUpdateForm { it.copy(troopHealth = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("health_base_input")
                        )
                    }

                    Text(
                        text = "$troopLabel Attack / Defense / Health vs. Player (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.troopAttackVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(troopAttackVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("attack_vs_player_input")
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.troopDefenseVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(troopDefenseVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defense_vs_player_input")
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.troopHealthVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(troopHealthVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("health_vs_player_input")
                        )
                    }

                    Text(
                        text = "$troopLabel Attack / Defense / Health While Marching vs. Player (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.marchingAttackVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingAttackVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("attack_marching_sop_input")
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.marchingDefenseVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingDefenseVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defense_marching_player_input")
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.marchingHealthVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingHealthVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("health_marching_player_input")
                        )
                    }

                    Text(
                        text = "$troopLabel vs. Player at Seat of Power (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    NumericField(
                        label = "$troopLabel Attack vs. Player at Seat of Power %",
                        value = formState.attackVsPlayerAtSop,
                        onValueChange = { v -> onUpdateForm { it.copy(attackVsPlayerAtSop = v) } },
                        isDecimal = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("attack_vs_player_sop_input")
                    )
                    Text(
                        text = "$troopLabel While Marching vs. Player at Seat of Power (%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.marchingAttackVsPlayerAtSop,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingAttackVsPlayerAtSop = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.marchingDefenseVsPlayerAtSop,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingDefenseVsPlayerAtSop = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.marchingHealthVsPlayerAtSop,
                            onValueChange = { v -> onUpdateForm { it.copy(marchingHealthVsPlayerAtSop = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Rally $troopLabel Attack / Defense / Health (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.rallyAttack,
                            onValueChange = { v -> onUpdateForm { it.copy(rallyAttack = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("rally_attack_input")
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.rallyDefense,
                            onValueChange = { v -> onUpdateForm { it.copy(rallyDefense = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.rallyHealth,
                            onValueChange = { v -> onUpdateForm { it.copy(rallyHealth = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "$troopLabel Attack / Defense / Health vs. Player at Strategic Terrain (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.attackVsStrategicTerrain,
                            onValueChange = { v -> onUpdateForm { it.copy(attackVsStrategicTerrain = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.defenseVsStrategicTerrain,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsStrategicTerrain = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.healthVsStrategicTerrain,
                            onValueChange = { v -> onUpdateForm { it.copy(healthVsStrategicTerrain = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "$troopLabel vs. Player's Troop Type — Attack / Defense / Health (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "vs. Player's Infantry",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.attackVsInfantry,
                            onValueChange = { v -> onUpdateForm { it.copy(attackVsInfantry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.defenseVsInfantry,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsInfantry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.healthVsInfantry,
                            onValueChange = { v -> onUpdateForm { it.copy(healthVsInfantry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "vs. Player's Ranged",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.attackVsRanged,
                            onValueChange = { v -> onUpdateForm { it.copy(attackVsRanged = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.defenseVsRanged,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsRanged = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.healthVsRanged,
                            onValueChange = { v -> onUpdateForm { it.copy(healthVsRanged = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "vs. Player's Cavalry",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.attackVsCavalry,
                            onValueChange = { v -> onUpdateForm { it.copy(attackVsCavalry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.defenseVsCavalry,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsCavalry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.healthVsCavalry,
                            onValueChange = { v -> onUpdateForm { it.copy(healthVsCavalry = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "vs. Player's Siege",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.attackVsSiege,
                            onValueChange = { v -> onUpdateForm { it.copy(attackVsSiege = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.defenseVsSiege,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsSiege = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.healthVsSiege,
                            onValueChange = { v -> onUpdateForm { it.copy(healthVsSiege = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Conditional Dragon PvP Attack Stats (shown if Lv 42+ & Gear OR Track Growth; else 1-line N/A)
                    if (!formState.shouldShowDragonStats) {
                        DragonStatsNaLine(tag = "submit_attack_dragon_na")
                    } else {
                        Text(
                            text = if (formState.isDragonCombatActive) {
                                "Dragon PvP Attack Stats — Active (Dragon Lv ${formState.parsedDragonLevel} + Gear)"
                            } else {
                                "Dragon PvP Attack Stats — Growth Tracking"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = ext.amberFg,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Dragon Attack / Defense / Health (%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(
                                label = "Attack %",
                                value = formState.dragonAttack,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonAttack = v) } },
                                isDecimal = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dragon_attack_input")
                            )
                            NumericField(
                                label = "Defense %",
                                value = formState.dragonDefense,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonDefense = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumericField(
                                label = "Health %",
                                value = formState.dragonHealth,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonHealth = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "Dragon Attack / Defense / Health vs. Player (%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(
                                label = "Attack %",
                                value = formState.dragonAttackVsPlayer,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonAttackVsPlayer = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumericField(
                                label = "Defense %",
                                value = formState.dragonDefenseVsPlayer,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonDefenseVsPlayer = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumericField(
                                label = "Health %",
                                value = formState.dragonHealthVsPlayer,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonHealthVsPlayer = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "Dragon Attack / Defense / Health While Marching vs. Player (%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(
                                label = "Attack %",
                                value = formState.dragonMarchingAttackVsPlayer,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonMarchingAttackVsPlayer = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumericField(
                                label = "Defense %",
                                value = formState.dragonMarchingDefenseVsPlayer,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonMarchingDefenseVsPlayer = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumericField(
                                label = "Health %",
                                value = formState.dragonMarchingHealthVsPlayer,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonMarchingHealthVsPlayer = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "Dragon Attack / Defense / Health vs. Player at Seat of Power (%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(
                                label = "Attack %",
                                value = formState.dragonAttackVsPlayerAtSop,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonAttackVsPlayerAtSop = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumericField(
                                label = "Defense %",
                                value = formState.dragonDefenseVsPlayerAtSop,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonDefenseVsPlayerAtSop = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumericField(
                                label = "Health %",
                                value = formState.dragonHealthVsPlayerAtSop,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonHealthVsPlayerAtSop = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // =========================================================================
            // AREA 3: DEFENSE PvP STAT SHEET — DEFENDING KEEP & SEAT OF POWER (3 SS REQ)
            // Authentic GoT:C PvP wording — Strictly isolated to Defense calculations
            // =========================================================================
            item(key = "area_3_defense") {
                StatAreaCard(
                    area = StatScreenshotArea.DEFENSE,
                    areaNumber = "AREA 3",
                    title = "$troopLabel — ${strings.areaDefenseTitle} (PvP)",
                    subtitle = "Submit 3 Defense screenshots covering Defense Gear Base, vs. Player, Seat of Power, Defender, Enemy Reductions & Dragon Defender PvP.",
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
                        text = "$troopLabel Attack / Defense / Health — Defense Loadout (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.defBaseAttack,
                            onValueChange = { v -> onUpdateForm { it.copy(defBaseAttack = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("def_base_attack_input")
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.defBaseDefense,
                            onValueChange = { v -> onUpdateForm { it.copy(defBaseDefense = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("def_base_defense_input")
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.defBaseHealth,
                            onValueChange = { v -> onUpdateForm { it.copy(defBaseHealth = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("def_base_health_input")
                        )
                    }

                    Text(
                        text = "$troopLabel Attack / Defense / Health vs. Player — Defense Loadout (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.defAttackVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(defAttackVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("def_attack_vs_player_input")
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.defDefenseVsPlayer,
                            onValueChange = { v -> onUpdateForm { it.copy(defDefenseVsPlayer = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("def_defense_vs_player_input")
                        )
                        NumericField(
                            label = "Health %",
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
                        text = "$troopLabel Defense & Health vs. Player at Seat of Power (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumericField(
                            label = "Defense vs. Player at SoP %",
                            value = formState.defenseVsPlayerAtSop,
                            onValueChange = { v -> onUpdateForm { it.copy(defenseVsPlayerAtSop = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defense_vs_player_sop_input")
                        )
                        NumericField(
                            label = "Health vs. Player at SoP %",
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
                        text = "Defender Attack / Defense / Health (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Defender Atk %",
                            value = formState.defenderAttack,
                            onValueChange = { v -> onUpdateForm { it.copy(defenderAttack = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defender_attack_input")
                        )
                        NumericField(
                            label = "Defender Def %",
                            value = formState.defenderDefense,
                            onValueChange = { v -> onUpdateForm { it.copy(defenderDefense = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defender_defense_input")
                        )
                        NumericField(
                            label = "Defender HP %",
                            value = formState.defenderHealth,
                            onValueChange = { v -> onUpdateForm { it.copy(defenderHealth = v) } },
                            isDecimal = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("defender_health_input")
                        )
                    }

                    Text(
                        text = "$troopLabel Attack / Defense / Health While Defending Seat of Power (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Attack %",
                            value = formState.sopDefenderAttack,
                            onValueChange = { v -> onUpdateForm { it.copy(sopDefenderAttack = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Defense %",
                            value = formState.sopDefenderDefense,
                            onValueChange = { v -> onUpdateForm { it.copy(sopDefenderDefense = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Health %",
                            value = formState.sopDefenderHealth,
                            onValueChange = { v -> onUpdateForm { it.copy(sopDefenderHealth = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Enemy Troop Attack / Defense / Health Reduction vs. Player (%)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(
                            label = "Atk Reduction %",
                            value = formState.enemyAttackReduction,
                            onValueChange = { v -> onUpdateForm { it.copy(enemyAttackReduction = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "Def Reduction %",
                            value = formState.enemyDefenseReduction,
                            onValueChange = { v -> onUpdateForm { it.copy(enemyDefenseReduction = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                        NumericField(
                            label = "HP Reduction %",
                            value = formState.enemyHealthReduction,
                            onValueChange = { v -> onUpdateForm { it.copy(enemyHealthReduction = v) } },
                            isDecimal = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Conditional Dragon PvP Defense Stats (shown if Lv 42+ & Gear OR Track Growth; else 1-line N/A)
                    if (!formState.shouldShowDragonStats) {
                        DragonStatsNaLine(tag = "submit_defense_dragon_na")
                    } else {
                        Text(
                            text = if (formState.isDragonCombatActive) {
                                "Dragon PvP Defense Stats — Active (Dragon Lv ${formState.parsedDragonLevel} + Gear)"
                            } else {
                                "Dragon PvP Defense Stats — Growth Tracking"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = ext.gainFg,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Dragon Defender Attack / Defense / Health (%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(
                                label = "Attack %",
                                value = formState.dragonDefenderAttack,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonDefenderAttack = v) } },
                                isDecimal = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dragon_defender_attack_input")
                            )
                            NumericField(
                                label = "Defense %",
                                value = formState.dragonDefenderDefense,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonDefenderDefense = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumericField(
                                label = "Health %",
                                value = formState.dragonDefenderHealth,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonDefenderHealth = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "Dragon Attack / Defense / Health While Defending Seat of Power (%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(
                                label = "Attack %",
                                value = formState.dragonSopDefenderAttack,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonSopDefenderAttack = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumericField(
                                label = "Defense %",
                                value = formState.dragonSopDefenderDefense,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonSopDefenderDefense = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                            NumericField(
                                label = "Health %",
                                value = formState.dragonSopDefenderHealth,
                                onValueChange = { v -> onUpdateForm { it.copy(dragonSopDefenderHealth = v) } },
                                isDecimal = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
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

@Composable
private fun AutoMarchRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = StatNumberSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DragonStatsNaLine(tag: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Dragon PvP Stats",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "N/A",
                style = StatNumberSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

