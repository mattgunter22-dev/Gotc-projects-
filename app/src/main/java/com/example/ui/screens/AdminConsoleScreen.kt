package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.UsernameValidator
import com.example.model.AccessAccount
import com.example.model.AccessStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.LocalWarLedgerColors
import com.example.ui.viewmodel.UiState

@Composable
fun AdminConsoleScreen(
    accountsState: UiState<List<AccessAccount>>,
    isSaving: Boolean,
    onBack: () -> Unit,
    onCreateMainAccount: (username: String, password: String, label: String, note: String) -> Unit,
    onSetAccountStatus: (AccessAccount, AccessStatus) -> Unit,
    onResetPassword: (AccessAccount, newPassword: String, unbindDevice: Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val clipboard = LocalClipboardManager.current
    val ext = LocalWarLedgerColors.current

    var newUsername by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var showNewPassword by remember { mutableStateOf(false) }
    var newLabel by remember { mutableStateOf("") }
    var newNote by remember { mutableStateOf("") }

    var resetTarget by remember { mutableStateOf<AccessAccount?>(null) }
    var resetPasswordText by remember { mutableStateOf("") }
    var resetUnbind by remember { mutableStateOf(true) }

    val usernameCheck = remember(newUsername) {
        if (newUsername.isBlank()) null else UsernameValidator.validateUsername(newUsername)
    }
    val passwordCheck = remember(newPassword) {
        if (newPassword.isBlank()) null else UsernameValidator.validatePassword(newPassword)
    }

    val allAccounts = (accountsState as? UiState.Success)?.data ?: emptyList()
    val mainAccounts = remember(allAccounts) { allAccounts.filter { it.isMainAccount() } }
    val subByParent = remember(allAccounts) {
        allAccounts.filter { !it.isMainAccount() }.groupBy { it.parentMainUsername }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("admin_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Admin Access Control",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Issue Main Usernames & Passwords. Suspending or revoking a Main Account immediately suspends all attached Code-1 War Leaders & Code-2 Submitters.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Issue New Main Account Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Create Main Account",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedTextField(
                            value = newUsername,
                            onValueChange = { newUsername = it.trim().lowercase().take(32) },
                            label = { Text("Main Username *") },
                            placeholder = { Text("e.g. house_omen_main") },
                            singleLine = true,
                            isError = usernameCheck is UsernameValidator.ValidationResult.Invalid,
                            supportingText = {
                                if (usernameCheck is UsernameValidator.ValidationResult.Invalid) {
                                    Text(usernameCheck.reason, color = MaterialTheme.colorScheme.error)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_new_username_input")
                        )
                        OutlinedTextField(
                            value = newPassword,
                            onValueChange = { newPassword = it.take(72) },
                            label = { Text("Password (8+ chars, stored hashed) *") },
                            singleLine = true,
                            isError = passwordCheck != null,
                            supportingText = {
                                if (passwordCheck != null) {
                                    Text(passwordCheck, color = MaterialTheme.colorScheme.error)
                                }
                            },
                            visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(onClick = { showNewPassword = !showNewPassword }) {
                                    Icon(
                                        imageVector = if (showNewPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Toggle password visibility"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_new_password_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = newLabel,
                                onValueChange = { newLabel = it.take(60) },
                                label = { Text("Team / Owner Label") },
                                placeholder = { Text("e.g. House Omen") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = newNote,
                                onValueChange = { newNote = it.take(120) },
                                label = { Text("Admin Note") },
                                placeholder = { Text("Kingdom / Clan") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = {
                                val u = newUsername
                                val p = newPassword
                                clipboard.setText(AnnotatedString("Stat War Planning Login\nUsername: $u\nPassword: $p"))
                                onCreateMainAccount(u, p, newLabel, newNote)
                                newUsername = ""
                                newPassword = ""
                                newLabel = ""
                                newNote = ""
                            },
                            enabled = !isSaving &&
                                usernameCheck is UsernameValidator.ValidationResult.Valid &&
                                passwordCheck == null &&
                                newPassword.length >= 8,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("admin_create_account_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Create Main Account & Copy Login")
                            }
                        }
                    }
                }
            }

            // Managed Main Accounts & Attached Code-1 War Leaders
            item {
                Text(
                    text = "Issued Main Accounts (${mainAccounts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            when (accountsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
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
                                text = accountsState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (mainAccounts.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.AdminPanelSettings,
                                title = "No Main Accounts Yet",
                                body = "Create a Main Account above for each alliance leader. Their Code 1 War Leaders will automatically appear nested underneath."
                            )
                        }
                    } else {
                        items(mainAccounts, key = { it.username }) { mainAcc ->
                            val attachedLeaders = subByParent[mainAcc.username].orEmpty()
                            MainAccountCard(
                                account = mainAcc,
                                attachedLeaders = attachedLeaders,
                                isSaving = isSaving,
                                onSetStatus = onSetAccountStatus,
                                onOpenResetPassword = { target ->
                                    resetTarget = target
                                    resetPasswordText = ""
                                    resetUnbind = true
                                },
                                onCopyUsername = { u ->
                                    clipboard.setText(AnnotatedString(u))
                                    onShowMessage("Copied username '$u'")
                                }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(48.dp)) }
        }
    }

    resetTarget?.let { target ->
        val resetErr = if (resetPasswordText.isBlank()) null else UsernameValidator.validatePassword(resetPasswordText)
        AlertDialog(
            onDismissRequest = { resetTarget = null },
            title = { Text("Reset Password for ${target.username}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = resetPasswordText,
                        onValueChange = { resetPasswordText = it.take(72) },
                        label = { Text("New Password (8+ chars)") },
                        singleLine = true,
                        isError = resetErr != null,
                        supportingText = {
                            if (resetErr != null) Text(resetErr, color = MaterialTheme.colorScheme.error)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = resetUnbind, onCheckedChange = { resetUnbind = it })
                        Text(
                            text = "Unbind current device (require re-login)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pw = resetPasswordText
                        clipboard.setText(AnnotatedString("Stat War Planning Reset\nUsername: ${target.username}\nNew Password: $pw"))
                        onResetPassword(target, pw, resetUnbind)
                        resetTarget = null
                    },
                    enabled = resetErr == null && resetPasswordText.length >= 8
                ) {
                    Text("Save & Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = { resetTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MainAccountCard(
    account: AccessAccount,
    attachedLeaders: List<AccessAccount>,
    isSaving: Boolean,
    onSetStatus: (AccessAccount, AccessStatus) -> Unit,
    onOpenResetPassword: (AccessAccount) -> Unit,
    onCopyUsername: (String) -> Unit
) {
    val ext = LocalWarLedgerColors.current
    val status = account.statusEnum()
    val statusBg = when (status) {
        AccessStatus.ACTIVE -> ext.gainBg
        AccessStatus.SUSPENDED -> ext.amberBg
        AccessStatus.REVOKED -> MaterialTheme.colorScheme.errorContainer
    }
    val statusFg = when (status) {
        AccessStatus.ACTIVE -> ext.gainFg
        AccessStatus.SUSPENDED -> ext.amberFg
        AccessStatus.REVOKED -> MaterialTheme.colorScheme.onErrorContainer
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.displayLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "@${account.username} • ${if (account.boundUid.isNotBlank()) "Claimed (${account.boundEmail.ifBlank { "bound" }})" else "Not yet claimed"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusBg
                ) {
                    Text(
                        text = status.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusFg,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (status != AccessStatus.ACTIVE) {
                    Button(
                        onClick = { onSetStatus(account, AccessStatus.ACTIVE) },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Reinstate All")
                    }
                } else {
                    OutlinedButton(
                        onClick = { onSetStatus(account, AccessStatus.SUSPENDED) },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("suspend_main_${account.username}")
                    ) {
                        Icon(Icons.Rounded.PauseCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Suspend All")
                    }
                }

                if (status != AccessStatus.REVOKED) {
                    OutlinedButton(
                        onClick = { onSetStatus(account, AccessStatus.REVOKED) },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("revoke_main_${account.username}")
                    ) {
                        Icon(
                            Icons.Rounded.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Revoke All", color = MaterialTheme.colorScheme.error)
                    }
                }

                IconButton(onClick = { onOpenResetPassword(account) }) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = "Reset password for ${account.username}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = { onCopyUsername(account.username) }) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy username ${account.username}"
                    )
                }
            }

            if (attachedLeaders.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Attached Code-1 War Leaders (${attachedLeaders.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                attachedLeaders.forEach { sub ->
                    val subStatus = if (status != AccessStatus.ACTIVE) status else sub.statusEnum()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${sub.displayLabel} (@${sub.username})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Code 1: ${sub.note} • ${subStatus.displayName}${if (status != AccessStatus.ACTIVE) " (via Main)" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (status == AccessStatus.ACTIVE) {
                            TextButton(
                                onClick = {
                                    val next = if (sub.statusEnum() == AccessStatus.ACTIVE) {
                                        AccessStatus.SUSPENDED
                                    } else {
                                        AccessStatus.ACTIVE
                                    }
                                    onSetStatus(sub, next)
                                }
                            ) {
                                Text(if (sub.statusEnum() == AccessStatus.ACTIVE) "Suspend" else "Reinstate")
                            }
                        }
                    }
                }
            }
        }
    }
}
