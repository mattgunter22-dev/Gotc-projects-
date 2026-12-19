package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.DiscordActivityBotService
import com.example.model.ActivityCheck
import com.example.model.ActivityTimeSlot
import com.example.model.Team
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalWarStrings
import com.example.ui.theme.LocalWarLedgerColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityCheckEditorCard(
    team: Team,
    channelIdInput: String,
    onChannelIdChange: (String) -> Unit,
    titleInput: String,
    onTitleChange: (String) -> Unit,
    postMessageInput: String,
    onPostMessageChange: (String) -> Unit,
    slots: List<ActivityTimeSlot>,
    onSlotsChange: (List<ActivityTimeSlot>) -> Unit,
    selectedPreset: String,
    onSelectPreset: (String, List<ActivityTimeSlot>) -> Unit,
    hasSavedTeamSpecs: Boolean,
    isBotConfigured: Boolean,
    verifiedChannelName: String?,
    discordErrorMessage: String? = null,
    isVerifyingChannel: Boolean,
    isSaving: Boolean,
    isTranslating: Boolean = false,
    onDismissDiscordError: () -> Unit = {},
    onVerifyChannel: (String) -> Unit,
    onTranslatePost: (targetLanguage: AppLanguage, bilingual: Boolean) -> Unit = { _, _ -> },
    onSaveTeamSpecs: () -> Unit,
    onPostActivityCheck: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalWarLedgerColors.current
    val currentLanguage = LocalAppLanguage.current
    val strings = LocalWarStrings.current
    var showPreview by remember { mutableStateOf(false) }
    var showTranslateDialog by remember { mutableStateOf(false) }
    var pickingEmojiForSlotIndex by remember { mutableStateOf<Int?>(null) }

    val hasDuplicateEmoji = remember(slots) {
        slots.map { it.emoji.trim() }.distinct().size != slots.size
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.discordEditorTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (hasSavedTeamSpecs) {
                            "Custom specs saved for ${team.name}. Edit your post, add/remove slots, save, or post live."
                        } else {
                            "Customize ${team.name}'s Discord post message and add or remove reaction slots to your team's specs."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Channel ID + Verify
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                OutlinedTextField(
                    value = channelIdInput,
                    onValueChange = { raw ->
                        onDismissDiscordError()
                        onChannelIdChange(DiscordActivityBotService.cleanSnowflake(raw))
                    },
                    label = { Text("Discord Channel ID") },
                    placeholder = { Text("17–20 digit ID or channel link") },
                    supportingText = {
                        Text("Copy Channel ID (Developer Mode) or paste a Discord channel link")
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("discord_channel_id_input")
                )
                OutlinedButton(
                    onClick = { onVerifyChannel(channelIdInput) },
                    enabled = !isVerifyingChannel && !isSaving && channelIdInput.length >= 17,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .heightIn(min = 52.dp)
                        .testTag("verify_discord_channel_button")
                ) {
                    if (isVerifyingChannel) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "Verify Channel",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Verify")
                    }
                }
            }

            if (!verifiedChannelName.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extendedColors.gainBg
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = extendedColors.gainFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Verified channel: #$verifiedChannelName",
                            style = MaterialTheme.typography.labelLarge,
                            color = extendedColors.gainFg,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (!discordErrorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discord_inline_error_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = discordErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissDiscordError,
                            modifier = Modifier.testTag("dismiss_discord_error_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss Discord error",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Post Title & Multi-line Discord Post Composer
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.writeDiscordPostStep,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { onTitleChange(it.take(80)) },
                    label = { Text("Post Title") },
                    placeholder = { Text("e.g. Dragonstone SoP — Online Roll Call") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("activity_check_title_input")
                )

                OutlinedTextField(
                    value = postMessageInput,
                    onValueChange = {
                        onPostMessageChange(it.take(DiscordActivityBotService.MAX_POST_LENGTH))
                    },
                    label = { Text("Discord Post Body (Announcement / Instructions)") },
                    placeholder = {
                        Text(
                            "Type the exact message the bot will post in Discord — e.g. SoP targets, rally times, gear/dragon prep, and what each reaction slot means for your team."
                        )
                    },
                    minLines = 4,
                    maxLines = 8,
                    supportingText = {
                        Text("${postMessageInput.length} / ${DiscordActivityBotService.MAX_POST_LENGTH} characters")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("activity_check_notes_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AssistChip(
                        onClick = {
                            onPostMessageChange(
                                "⚔️ **SoP Roll Call!** React below with EVERY time window you can be online to join rallies, reinforce, or hold shifts. Make sure war gear & dragons are ready before your window."
                            )
                        },
                        label = { Text("Insert SoP Template") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("insert_sop_post_template")
                    )
                    AssistChip(
                        onClick = {
                            onPostMessageChange(
                                "🔥 **Rally Readiness Check!** Tap your reaction below if you can join or fill rallies in the upcoming drop. Leaders are building squad assignments from your reactions."
                            )
                        },
                        label = { Text("Insert Rally Template") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("insert_rally_post_template")
                    )
                    if (postMessageInput.isNotBlank()) {
                        AssistChip(
                            onClick = { onPostMessageChange("") },
                            label = { Text("Clear Post") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("clear_post_template")
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Customizable Reaction Slots Section
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.customizeSlotsStep} (${slots.size}/${DiscordActivityBotService.MAX_SLOTS})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Add or remove slots, tap an emoji to swap it, or reorder to match your team.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Quick starting templates
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedPreset == "WAR_WINDOWS",
                        onClick = {
                            onSelectPreset("WAR_WINDOWS", DiscordActivityBotService.PRESET_WAR_WINDOWS)
                        },
                        label = { Text("24h UTC Windows") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("preset_war_windows_chip")
                    )
                    FilterChip(
                        selected = selectedPreset == "QUICK_RALLY",
                        onClick = {
                            onSelectPreset("QUICK_RALLY", DiscordActivityBotService.PRESET_QUICK_RALLY)
                        },
                        label = { Text("Quick Rally") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("preset_quick_rally_chip")
                    )
                    FilterChip(
                        selected = selectedPreset == "SOP_SHIFTS",
                        onClick = {
                            onSelectPreset("SOP_SHIFTS", DiscordActivityBotService.PRESET_SOP_SHIFTS)
                        },
                        label = { Text("SoP Shifts") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("preset_sop_shifts_chip")
                    )
                }

                // Editable slot rows with emoji picker, reorder, and delete
                SlotEditorList(
                    slots = slots,
                    onSlotsChange = onSlotsChange,
                    onRequestPickEmoji = { idx -> pickingEmojiForSlotIndex = idx }
                )

                if (hasDuplicateEmoji) {
                    Text(
                        text = "Each reaction slot needs a unique emoji. Tap a duplicate emoji to swap it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Add Slot button
                OutlinedButton(
                    onClick = {
                        if (slots.size < DiscordActivityBotService.MAX_SLOTS) {
                            val nextEmoji = DiscordActivityBotService.nextUnusedEmoji(slots)
                            val newSlot = ActivityTimeSlot(
                                emoji = nextEmoji,
                                label = "Custom Slot ${slots.size + 1}",
                                isUnavailableSlot = nextEmoji == "❌"
                            )
                            onSlotsChange(slots + newSlot)
                        }
                    },
                    enabled = slots.size < DiscordActivityBotService.MAX_SLOTS && !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("add_activity_slot_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (slots.size < DiscordActivityBotService.MAX_SLOTS) {
                            "${strings.addSlot} (${slots.size}/${DiscordActivityBotService.MAX_SLOTS})"
                        } else {
                            "Maximum ${DiscordActivityBotService.MAX_SLOTS} Slots Reached"
                        }
                    )
                }
            }

            // Worldwide AI Translation + Live Preview row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showTranslateDialog = true },
                    enabled = !isSaving && !isTranslating && slots.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("translate_discord_post_button")
                ) {
                    if (isTranslating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(strings.translatingLabel, maxLines = 1)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(strings.translatePostAction, maxLines = 1)
                    }
                }

                TextButton(
                    onClick = { showPreview = !showPreview },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("toggle_discord_preview_button")
                ) {
                    Icon(
                        imageVector = if (showPreview) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (showPreview) strings.hidePreview else strings.previewDiscordPost,
                        maxLines = 1
                    )
                }
            }

            if (showPreview) {
                DiscordPostPreviewBox(
                    team = team,
                    title = titleInput.ifBlank { "${team.name} Online Activity Check" },
                    postMessage = postMessageInput,
                    slots = slots
                )
            }

            if (!discordErrorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discord_post_error_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = discordErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Primary Actions: Save Team Specs + Post to Discord
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSaveTeamSpecs,
                    enabled = !isSaving && !isTranslating && slots.isNotEmpty() && !hasDuplicateEmoji,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("save_team_bot_specs_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(strings.saveTeamSpecs, maxLines = 1)
                }

                Button(
                    onClick = onPostActivityCheck,
                    enabled = !isSaving &&
                        !isTranslating &&
                        channelIdInput.length >= 17 &&
                        slots.isNotEmpty() &&
                        !hasDuplicateEmoji,
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 52.dp)
                        .testTag("post_activity_check_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Posting...")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(strings.postToDiscord, maxLines = 1)
                    }
                }
            }
        }
    }

    if (showTranslateDialog) {
        TranslateDiscordPostDialog(
            initialLanguage = currentLanguage,
            onDismiss = { showTranslateDialog = false },
            onTranslate = { targetLang, bilingual ->
                showTranslateDialog = false
                onTranslatePost(targetLang, bilingual)
            }
        )
    }

    // Emoji picker dialog for swapping a slot's reaction emoji
    pickingEmojiForSlotIndex?.let { slotIndex ->
        val usedByOthers = slots.mapIndexedNotNull { idx, slot ->
            if (idx == slotIndex) null else slot.emoji
        }.toSet()
        EmojiPickerDialog(
            currentEmoji = slots.getOrNull(slotIndex)?.emoji.orEmpty(),
            usedEmojis = usedByOthers,
            onSelect = { chosen ->
                onSlotsChange(
                    slots.toMutableList().also { list ->
                        if (slotIndex in list.indices) {
                            list[slotIndex] = list[slotIndex].copy(
                                emoji = chosen,
                                isUnavailableSlot = chosen == "❌"
                            )
                        }
                    }
                )
                pickingEmojiForSlotIndex = null
            },
            onDismiss = { pickingEmojiForSlotIndex = null }
        )
    }
}

@Composable
fun SlotEditorList(
    slots: List<ActivityTimeSlot>,
    onSlotsChange: (List<ActivityTimeSlot>) -> Unit,
    onRequestPickEmoji: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        slots.forEachIndexed { idx, slot ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Tappable emoji selector (48dp touch target)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onRequestPickEmoji(idx) }
                            .testTag("slot_emoji_picker_$idx")
                    ) {
                        Text(
                            text = slot.emoji,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    OutlinedTextField(
                        value = slot.label,
                        onValueChange = { updated ->
                            onSlotsChange(
                                slots.toMutableList().also { list ->
                                    list[idx] = slot.copy(label = updated.take(60))
                                }
                            )
                        },
                        singleLine = true,
                        label = { Text("Slot ${idx + 1}") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slot_label_input_$idx")
                    )

                    // Reorder up/down + Remove controls
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (slots.size > 1) {
                                IconButton(
                                    onClick = {
                                        if (idx > 0) {
                                            onSlotsChange(
                                                slots.toMutableList().also { list ->
                                                    val item = list.removeAt(idx)
                                                    list.add(idx - 1, item)
                                                }
                                            )
                                        }
                                    },
                                    enabled = idx > 0,
                                    modifier = Modifier.testTag("slot_move_up_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = "Move slot up",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (idx < slots.lastIndex) {
                                            onSlotsChange(
                                                slots.toMutableList().also { list ->
                                                    val item = list.removeAt(idx)
                                                    list.add(idx + 1, item)
                                                }
                                            )
                                        }
                                    },
                                    enabled = idx < slots.lastIndex,
                                    modifier = Modifier.testTag("slot_move_down_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = "Move slot down",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (slots.size > DiscordActivityBotService.MIN_SLOTS) {
                                        onSlotsChange(
                                            slots.toMutableList().also { it.removeAt(idx) }
                                        )
                                    }
                                },
                                enabled = slots.size > DiscordActivityBotService.MIN_SLOTS,
                                modifier = Modifier.testTag("slot_remove_$idx")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove slot ${idx + 1}",
                                    tint = if (slots.size > DiscordActivityBotService.MIN_SLOTS) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscordPostPreviewBox(
    team: Team,
    title: String,
    postMessage: String,
    slots: List<ActivityTimeSlot>
) {
    val extendedColors = LocalWarLedgerColors.current
    val tagPrefix = if (team.allegianceTag.isNotBlank()) "[${team.allegianceTag}] " else ""

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extendedColors.amberFg.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "DISCORD POST PREVIEW",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = extendedColors.amberFg
            )
            Text(
                text = "$tagPrefix${team.name} — Activity Check: $title",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "⚔️ Stat War Planning Activity Check — $title",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (postMessage.isNotBlank()) {
                        Text(
                            text = postMessage.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "React below to check in:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    slots.forEach { slot ->
                        Text(
                            text = "${slot.emoji}  ${slot.label.ifBlank { "Slot" }}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                slots.forEach { slot ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "${slot.emoji} 1",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmojiPickerDialog(
    currentEmoji: String,
    usedEmojis: Set<String>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose Slot Reaction Emoji") },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DiscordActivityBotService.SLOT_EMOJI_POOL.forEach { emoji ->
                    val isUsedElsewhere = emoji in usedEmojis
                    val isCurrent = emoji == currentEmoji
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isCurrent -> MaterialTheme.colorScheme.primaryContainer
                            isUsedElsewhere -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = if (isCurrent) 2.dp else 1.dp,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clickable(enabled = !isUsedElsewhere) { onSelect(emoji) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun EditPostedActivityCheckDialog(
    check: ActivityCheck,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, postMessage: String, updatedSlots: List<ActivityTimeSlot>) -> Unit
) {
    var editTitle by remember(check.id) { mutableStateOf(check.title) }
    var editPost by remember(check.id) { mutableStateOf(check.notes) }
    var editSlots by remember(check.id) {
        mutableStateOf(
            check.slotEmojis.indices.map { idx ->
                val emoji = check.slotEmojis[idx]
                ActivityTimeSlot(
                    emoji = emoji,
                    label = check.slotLabels.getOrElse(idx) { "Slot ${idx + 1}" },
                    isUnavailableSlot = emoji == "❌"
                )
            }
        )
    }
    var pickingEmojiIndex by remember { mutableStateOf<Int?>(null) }
    val hasDuplicateEmoji = remember(editSlots) {
        editSlots.map { it.emoji.trim() }.distinct().size != editSlots.size
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Edit Live Discord Post") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Edits update the live Discord message and sync added/removed reaction emojis automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = editTitle,
                    onValueChange = { editTitle = it.take(80) },
                    label = { Text("Post Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editPost,
                    onValueChange = { editPost = it.take(DiscordActivityBotService.MAX_POST_LENGTH) },
                    label = { Text("Discord Post Message") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Reaction Slots (${editSlots.size}/${DiscordActivityBotService.MAX_SLOTS})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                SlotEditorList(
                    slots = editSlots,
                    onSlotsChange = { editSlots = it },
                    onRequestPickEmoji = { idx -> pickingEmojiIndex = idx }
                )
                if (hasDuplicateEmoji) {
                    Text(
                        text = "Each reaction slot must use a unique emoji.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (editSlots.size < DiscordActivityBotService.MAX_SLOTS) {
                            val nextEmoji = DiscordActivityBotService.nextUnusedEmoji(editSlots)
                            editSlots = editSlots + ActivityTimeSlot(
                                emoji = nextEmoji,
                                label = "Custom Slot ${editSlots.size + 1}",
                                isUnavailableSlot = nextEmoji == "❌"
                            )
                        }
                    },
                    enabled = editSlots.size < DiscordActivityBotService.MAX_SLOTS && !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Slot")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(editTitle, editPost, editSlots) },
                enabled = !isSaving && editTitle.isNotBlank() && editSlots.isNotEmpty() && !hasDuplicateEmoji,
                modifier = Modifier.testTag("confirm_edit_activity_check_button")
            ) {
                Text(if (isSaving) "Updating..." else "Update Discord Post")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Cancel")
            }
        }
    )

    pickingEmojiIndex?.let { slotIndex ->
        val usedByOthers = editSlots.mapIndexedNotNull { idx, slot ->
            if (idx == slotIndex) null else slot.emoji
        }.toSet()
        EmojiPickerDialog(
            currentEmoji = editSlots.getOrNull(slotIndex)?.emoji.orEmpty(),
            usedEmojis = usedByOthers,
            onSelect = { chosen ->
                editSlots = editSlots.toMutableList().also { list ->
                    if (slotIndex in list.indices) {
                        list[slotIndex] = list[slotIndex].copy(
                            emoji = chosen,
                            isUnavailableSlot = chosen == "❌"
                        )
                    }
                }
                pickingEmojiIndex = null
            },
            onDismiss = { pickingEmojiIndex = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TranslateDiscordPostDialog(
    initialLanguage: AppLanguage,
    onDismiss: () -> Unit,
    onTranslate: (targetLanguage: AppLanguage, bilingual: Boolean) -> Unit
) {
    val strings = LocalWarStrings.current
    var selectedLang by remember {
        mutableStateOf(
            if (initialLanguage == AppLanguage.ENGLISH) AppLanguage.SPANISH else initialLanguage
        )
    }
    var bilingual by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Translate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(strings.translatePostAction) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Choose a target language for your Discord title, post body, and all reaction slot labels:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = selectedLang == lang,
                            onClick = { selectedLang = lang },
                            label = { Text(lang.nativeName) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("translate_target_${lang.code}")
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { bilingual = !bilingual },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = bilingual,
                        onCheckedChange = { bilingual = it }
                    )
                    Text(
                        text = strings.bilingualOption,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onTranslate(selectedLang, bilingual) },
                modifier = Modifier.testTag("confirm_translate_discord_post_button")
            ) {
                Text(strings.translatePostAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}
