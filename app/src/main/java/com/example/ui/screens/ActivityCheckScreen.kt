package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DiscordActivityBotService
import com.example.data.TranslatedDiscordPost
import com.example.model.ActivityCheck
import com.example.model.ActivityCheckStatus
import com.example.model.ActivityTimeSlot
import com.example.model.PlayerStatProfile
import com.example.model.Team
import com.example.model.TeamDiscordBotConfig
import com.example.ui.components.ActivityCheckEditorCard
import com.example.ui.components.EditPostedActivityCheckDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalWarStrings
import com.example.ui.theme.LocalWarLedgerColors
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityCheckScreen(
    team: Team,
    members: List<PlayerStatProfile>,
    activityChecksState: UiState<List<ActivityCheck>>,
    teamBotConfig: TeamDiscordBotConfig?,
    isBotConfigured: Boolean,
    discordTokenIssue: String? = null,
    savedChannelId: String,
    verifiedChannelName: String?,
    discordErrorMessage: String? = null,
    isVerifyingChannel: Boolean,
    isSaving: Boolean,
    isTranslating: Boolean = false,
    syncingCheckId: String?,
    onDismissDiscordError: () -> Unit = {},
    onVerifyChannel: (String) -> Unit,
    onTranslatePost: (
        title: String,
        postMessage: String,
        slots: List<ActivityTimeSlot>,
        targetLanguage: AppLanguage,
        bilingual: Boolean,
        onResult: (TranslatedDiscordPost) -> Unit
    ) -> Unit = { _, _, _, _, _, _ -> },
    onSaveTeamSpecs: (channelId: String, defaultTitle: String, postMessage: String, slots: List<ActivityTimeSlot>) -> Unit,
    onPostActivityCheck: (channelId: String, title: String, notes: String, slots: List<ActivityTimeSlot>, onSuccess: () -> Unit) -> Unit,
    onEditActivityCheck: (check: ActivityCheck, title: String, postMessage: String, slots: List<ActivityTimeSlot>, onSuccess: () -> Unit) -> Unit,
    onSyncActivityCheck: (ActivityCheck) -> Unit,
    onToggleStatus: (ActivityCheck) -> Unit,
    onDeleteActivityCheck: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val strings = LocalWarStrings.current

    val checksList = (activityChecksState as? UiState.Success)?.data.orEmpty()
    val latestKnownChannel = teamBotConfig?.channelId?.takeIf { it.isNotBlank() }
        ?: savedChannelId.ifBlank { checksList.firstOrNull()?.channelId.orEmpty() }

    var channelIdInput by rememberSaveable(team.id) { mutableStateOf(latestKnownChannel) }
    var titleInput by rememberSaveable(team.id) { mutableStateOf("") }
    var postMessageInput by rememberSaveable(team.id) { mutableStateOf("") }
    var selectedPreset by rememberSaveable(team.id) { mutableStateOf("WAR_WINDOWS") }
    var slots by remember(team.id) { mutableStateOf(DiscordActivityBotService.PRESET_WAR_WINDOWS) }
    var hydratedFromConfig by rememberSaveable(team.id) { mutableStateOf(false) }
    var userEditedDraft by rememberSaveable(team.id) { mutableStateOf(false) }

    var editingCheck by remember { mutableStateOf<ActivityCheck?>(null) }
    var pendingDeleteCheck by remember { mutableStateOf<ActivityCheck?>(null) }

    LaunchedEffect(latestKnownChannel) {
        if (channelIdInput.isBlank() && latestKnownChannel.isNotBlank()) {
            channelIdInput = latestKnownChannel
        }
    }

    // Hydrate the team's saved Discord Bot specs once loaded, without overwriting anything the user already typed
    LaunchedEffect(team.id, teamBotConfig) {
        if (teamBotConfig != null && !hydratedFromConfig) {
            if (channelIdInput.isBlank() && teamBotConfig.channelId.isNotBlank()) {
                channelIdInput = teamBotConfig.channelId
            }
            if (!userEditedDraft) {
                if (titleInput.isBlank() && teamBotConfig.defaultTitle.isNotBlank()) {
                    titleInput = teamBotConfig.defaultTitle
                }
                if (postMessageInput.isBlank() && teamBotConfig.postMessage.isNotBlank()) {
                    postMessageInput = teamBotConfig.postMessage
                }
                val savedSlots = teamBotConfig.toSlots()
                if (savedSlots.isNotEmpty()) {
                    slots = savedSlots
                    selectedPreset = "CUSTOM"
                }
            }
            hydratedFromConfig = true
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "header_banner") {
                BotStatusBanner(
                    teamName = team.name,
                    isBotConfigured = isBotConfigured,
                    discordTokenIssue = discordTokenIssue,
                    verifiedChannelName = verifiedChannelName
                )
            }

            item(key = "bot_editor_card") {
                ActivityCheckEditorCard(
                    team = team,
                    channelIdInput = channelIdInput,
                    onChannelIdChange = { channelIdInput = it },
                    titleInput = titleInput,
                    onTitleChange = {
                        userEditedDraft = true
                        titleInput = it
                    },
                    postMessageInput = postMessageInput,
                    onPostMessageChange = {
                        userEditedDraft = true
                        postMessageInput = it
                    },
                    slots = slots,
                    onSlotsChange = { updated ->
                        userEditedDraft = true
                        slots = updated
                        selectedPreset = "CUSTOM"
                    },
                    selectedPreset = selectedPreset,
                    onSelectPreset = { presetKey, presetSlots ->
                        userEditedDraft = true
                        selectedPreset = presetKey
                        slots = presetSlots
                    },
                    hasSavedTeamSpecs = teamBotConfig != null,
                    isBotConfigured = isBotConfigured,
                    verifiedChannelName = verifiedChannelName,
                    discordErrorMessage = discordErrorMessage,
                    isVerifyingChannel = isVerifyingChannel,
                    isSaving = isSaving,
                    isTranslating = isTranslating,
                    onDismissDiscordError = onDismissDiscordError,
                    onVerifyChannel = onVerifyChannel,
                    onTranslatePost = { targetLang, bilingual ->
                        onTranslatePost(
                            titleInput.ifBlank { "${team.name} Online Activity Check" },
                            postMessageInput,
                            slots,
                            targetLang,
                            bilingual
                        ) { translated ->
                            titleInput = translated.title
                            postMessageInput = translated.postMessage
                            slots = translated.slots
                            selectedPreset = "CUSTOM"
                        }
                    },
                    onSaveTeamSpecs = {
                        onSaveTeamSpecs(
                            channelIdInput,
                            titleInput,
                            postMessageInput,
                            slots
                        )
                    },
                    onPostActivityCheck = {
                        onPostActivityCheck(
                            channelIdInput,
                            titleInput.ifBlank { "${team.name} Online Activity Check" },
                            postMessageInput,
                            slots
                        ) {
                            // Keep team's custom post & slots in editor for fast reuse!
                        }
                    }
                )
            }

            item(key = "rollcalls_section_title") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EventAvailable,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = strings.rollCallsTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${checksList.size}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            when (activityChecksState) {
                is UiState.Loading -> {
                    item(key = "loading_checks") {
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
                    item(key = "error_checks") {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = activityChecksState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    if (checksList.isEmpty()) {
                        item(key = "empty_checks") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FactCheck,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = "No Discord activity checks posted yet",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Customize your team's post and reaction slots above, then post to Discord. Tap Sync Reactions anytime to compile your private War Leader online list.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(checksList, key = { it.id }) { check ->
                            ActivityCheckRollCallCard(
                                check = check,
                                members = members,
                                isBotConfigured = isBotConfigured,
                                isSyncing = syncingCheckId == check.id,
                                onSync = { onSyncActivityCheck(check) },
                                onEdit = { editingCheck = check },
                                onCopySummary = {
                                    val summary = buildPlainTextRollCall(team.name, check, members)
                                    clipboardManager.setText(AnnotatedString(summary))
                                    onShowMessage("Copied online roll-call list to clipboard!")
                                },
                                onToggleStatus = { onToggleStatus(check) },
                                onRequestDelete = { pendingDeleteCheck = check }
                            )
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    editingCheck?.let { checkToEdit ->
        EditPostedActivityCheckDialog(
            check = checkToEdit,
            isSaving = isSaving,
            onDismiss = { editingCheck = null },
            onSave = { updatedTitle, updatedPost, updatedSlots ->
                onEditActivityCheck(checkToEdit, updatedTitle, updatedPost, updatedSlots) {
                    editingCheck = null
                }
            }
        )
    }

    pendingDeleteCheck?.let { toDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCheck = null },
            title = { Text("Delete Activity Check?") },
            text = {
                Text("Remove \"${toDelete.title}\" from Stat War Planning? The original Discord message will remain in your channel.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteActivityCheck(toDelete.id)
                        pendingDeleteCheck = null
                    },
                    modifier = Modifier.testTag("confirm_delete_check_button")
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCheck = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun BotStatusBanner(
    teamName: String,
    isBotConfigured: Boolean,
    discordTokenIssue: String?,
    verifiedChannelName: String?
) {
    val extendedColors = LocalWarLedgerColors.current
    val containerColor = if (isBotConfigured) extendedColors.gainBg else extendedColors.amberBg
    val contentColor = if (isBotConfigured) extendedColors.gainFg else extendedColors.amberFg

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (isBotConfigured) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isBotConfigured) {
                        "Discord Check-In Bot Ready • Private to $teamName Leaders"
                    } else {
                        "Discord Bot Token Needs Attention in AI Studio Secrets"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
                Text(
                    text = if (isBotConfigured) {
                        val chanSuffix = verifiedChannelName?.let { " Active channel: #$it." }.orEmpty()
                        "Customize $teamName's Discord post and reaction slots below, save team specs for your co-leaders, and sync check-ins anytime.$chanSuffix"
                    } else {
                        discordTokenIssue
                            ?: "Add DISCORD_BOT_TOKEN in the Secrets panel in AI Studio. You can still design and save $teamName's custom post and reaction slots below."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityCheckRollCallCard(
    check: ActivityCheck,
    members: List<PlayerStatProfile>,
    isBotConfigured: Boolean,
    isSyncing: Boolean,
    onSync: () -> Unit,
    onEdit: () -> Unit,
    onCopySummary: () -> Unit,
    onToggleStatus: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val extendedColors = LocalWarLedgerColors.current
    val isOpen = check.statusEnum() == ActivityCheckStatus.OPEN

    val peakSlotInfo = remember(check) {
        check.slotEmojis.indices
            .filter { idx -> check.slotEmojis.getOrNull(idx) != "❌" }
            .map { idx -> idx to check.checkInsForSlot(idx).size }
            .maxByOrNull { it.second }
            ?.takeIf { it.second > 0 }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("activity_check_card_${check.id}"),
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
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = check.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = if (isOpen) extendedColors.gainBg else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (isOpen) "Open" else "Closed",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isOpen) extendedColors.gainFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${check.totalUniqueResponders} checked in",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = "Synced ${formatCheckTimestamp(check.lastSyncedAt?.toDate())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        enabled = isBotConfigured,
                        modifier = Modifier.testTag("edit_check_${check.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit Discord Post & Slots",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onToggleStatus,
                        modifier = Modifier.testTag("toggle_status_check_${check.id}")
                    ) {
                        Icon(
                            imageVector = if (isOpen) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = if (isOpen) "Close Roll Call" else "Reopen Roll Call",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.testTag("delete_check_${check.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete Activity Check",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (check.notes.isNotBlank()) {
                Text(
                    text = check.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (peakSlotInfo != null) {
                val (peakIdx, peakCount) = peakSlotInfo
                val peakEmoji = check.slotEmojis.getOrElse(peakIdx) { "" }
                val peakLabel = check.slotLabels.getOrElse(peakIdx) { "Slot ${peakIdx + 1}" }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extendedColors.amberBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Peak Window: $peakEmoji $peakLabel ($peakCount online)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = extendedColors.amberFg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSync,
                    enabled = isBotConfigured && !isSyncing,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("sync_check_${check.id}")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Syncing...")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Sync Reactions")
                    }
                }

                OutlinedButton(
                    onClick = onCopySummary,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("copy_check_${check.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Copy List")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                check.slotEmojis.indices.forEach { idx ->
                    val emoji = check.slotEmojis.getOrElse(idx) { "•" }
                    val label = check.slotLabels.getOrElse(idx) { "Slot ${idx + 1}" }
                    val responders = check.checkInsForSlot(idx)
                    val isUnavailable = emoji == "❌"

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$emoji  $label",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = when {
                                    responders.isEmpty() -> MaterialTheme.colorScheme.surfaceVariant
                                    isUnavailable -> MaterialTheme.colorScheme.errorContainer
                                    else -> extendedColors.gainBg
                                }
                            ) {
                                Text(
                                    text = if (isUnavailable) "${responders.size}" else "${responders.size} online",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        responders.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
                                        isUnavailable -> MaterialTheme.colorScheme.onErrorContainer
                                        else -> extendedColors.gainFg
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        if (responders.isEmpty()) {
                            Text(
                                text = "No reactions yet — tap Sync Reactions after members react in Discord.",
                                style = MaterialTheme.typography.bodySmall,
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                responders.forEach { discordDisplay ->
                                    val matchedProfile = remember(discordDisplay, members) {
                                        matchDiscordUserToRoster(discordDisplay, members)
                                    }
                                    ResponderBadge(
                                        discordName = discordDisplay,
                                        matchedProfile = matchedProfile
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResponderBadge(
    discordName: String,
    matchedProfile: PlayerStatProfile?
) {
    val extendedColors = LocalWarLedgerColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = discordName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (matchedProfile != null) {
                val troop = matchedProfile.troopEnum()
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = extendedColors.troopBackground(troop)
                ) {
                    Text(
                        text = "${troop.shortLabel} T${matchedProfile.troopTier} • ${formatCompactNumber(matchedProfile.effectiveMarchPower)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = extendedColors.troopForeground(troop),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

private fun matchDiscordUserToRoster(
    discordDisplay: String,
    members: List<PlayerStatProfile>
): PlayerStatProfile? {
    val normalizedDiscord = discordDisplay.lowercase().replace("@", "").trim()
    if (normalizedDiscord.length < 2) return null
    val primaryToken = normalizedDiscord.substringBefore("(").trim()
    val handleToken = normalizedDiscord.substringAfter("(", "").substringBefore(")").trim()

    return members.firstOrNull { member ->
        val pName = member.playerName.lowercase().trim()
        if (pName.length < 2) return@firstOrNull false
        pName == primaryToken ||
            (handleToken.isNotBlank() && pName == handleToken) ||
            (pName.length >= 3 && (primaryToken.contains(pName) || pName.contains(primaryToken))) ||
            (handleToken.length >= 3 && (handleToken.contains(pName) || pName.contains(handleToken)))
    }
}

private fun buildPlainTextRollCall(
    teamName: String,
    check: ActivityCheck,
    members: List<PlayerStatProfile>
): String = buildString {
    appendLine("⚔️ $teamName — ${check.title}")
    appendLine("Checked In: ${check.totalUniqueResponders} unique players")
    appendLine()
    check.slotEmojis.indices.forEach { idx ->
        val emoji = check.slotEmojis.getOrElse(idx) { "•" }
        val label = check.slotLabels.getOrElse(idx) { "Slot ${idx + 1}" }
        val responders = check.checkInsForSlot(idx)
        appendLine("$emoji $label (${responders.size}):")
        if (responders.isEmpty()) {
            appendLine("  — None")
        } else {
            responders.forEach { name ->
                val matched = matchDiscordUserToRoster(name, members)
                if (matched != null) {
                    val troop = matched.troopEnum()
                    appendLine("  • $name [${troop.shortLabel} T${matched.troopTier}, ${formatCompactNumber(matched.effectiveMarchPower)}]")
                } else {
                    appendLine("  • $name")
                }
            }
        }
        appendLine()
    }
}.trim()

private fun formatCompactNumber(value: Long): String = when {
    value >= 1_000_000_000L -> String.format(Locale.US, "%.1fB", value / 1_000_000_000.0)
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 1_000L -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}

private fun formatCheckTimestamp(date: Date?): String {
    if (date == null) return "just now"
    return SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(date)
}
