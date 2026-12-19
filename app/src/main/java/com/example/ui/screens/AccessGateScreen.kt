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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.UsernameValidator
import com.example.ui.viewmodel.AccessGateState

private enum class UnlockMode(val label: String) {
    MAIN_LOGIN("Login"),
    CODE_1_LEADER("T1 / Leader"),
    CODE_2_SUBMIT("Code 2 • Submit")
}

@Composable
fun AccessGateScreen(
    gateState: AccessGateState,
    defaultDisplayName: String,
    isSaving: Boolean,
    onUnlockWithCredentials: (username: String, password: String) -> Unit,
    onRegisterCode1Leader: (code1: String, username: String, password: String, displayLabel: String) -> Unit,
    onJoinCode2Submitter: (code2: String, displayName: String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (gateState) {
        is AccessGateState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is AccessGateState.Suspended -> {
            AccessLockedView(
                isRevoked = false,
                reason = gateState.reason,
                onSignOut = onSignOut,
                modifier = modifier
            )
        }
        is AccessGateState.Revoked -> {
            AccessLockedView(
                isRevoked = true,
                reason = gateState.reason,
                onSignOut = onSignOut,
                modifier = modifier
            )
        }
        is AccessGateState.NeedsUnlock -> {
            UnlockFormView(
                defaultDisplayName = defaultDisplayName,
                isSaving = isSaving,
                onUnlockWithCredentials = onUnlockWithCredentials,
                onRegisterCode1Leader = onRegisterCode1Leader,
                onJoinCode2Submitter = onJoinCode2Submitter,
                onSignOut = onSignOut,
                modifier = modifier
            )
        }
        is AccessGateState.Active -> Unit
    }
}

@Composable
private fun AccessLockedView(
    isRevoked: Boolean,
    reason: String,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = if (isRevoked) Icons.Rounded.Block else Icons.Rounded.PauseCircleOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(52.dp)
                )
                Text(
                    text = if (isRevoked) "Access Revoked" else "Access Suspended",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (isRevoked) {
                        "Contact your Stat War Planning Admin to be issued a new access account."
                    } else {
                        "Your data is safely preserved. Access will unlock automatically once the Admin reinstates the Main Account."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("locked_sign_out_button")
                ) {
                    Text("Sign Out")
                }
            }
        }
    }
}

@Composable
private fun UnlockFormView(
    defaultDisplayName: String,
    isSaving: Boolean,
    onUnlockWithCredentials: (String, String) -> Unit,
    onRegisterCode1Leader: (String, String, String, String) -> Unit,
    onJoinCode2Submitter: (String, String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf(UnlockMode.MAIN_LOGIN) }

    // Mode 1: Main Account or returning War Leader login
    var loginUsername by remember { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }
    var showLoginPassword by remember { mutableStateOf(false) }

    // Mode 2: Code 1 War Leader self-registration
    var code1Input by remember { mutableStateOf("") }
    var newLeaderUsername by remember { mutableStateOf("") }
    var newLeaderPassword by remember { mutableStateOf("") }
    var showNewLeaderPassword by remember { mutableStateOf(false) }
    var leaderDisplayLabel by remember { mutableStateOf(defaultDisplayName) }

    // Mode 3: Code 2 Stat Submitter onboarding
    var code2Input by remember { mutableStateOf("") }
    var submitterName by remember { mutableStateOf(defaultDisplayName) }

    val usernameValidation = remember(newLeaderUsername) {
        if (newLeaderUsername.isBlank()) null else UsernameValidator.validateUsername(newLeaderUsername)
    }
    val passwordValidationError = remember(newLeaderPassword) {
        if (newLeaderPassword.isBlank()) null else UsernameValidator.validatePassword(newLeaderPassword)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Unlock Stat War Planning",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Each team stays 100% private. Sign in with your Admin Main Account, join with your team's T1 / Leader Code (Code 1), or submit stats with Code 2.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UnlockMode.entries.forEach { tab ->
                        FilterChip(
                            selected = mode == tab,
                            onClick = { mode = tab },
                            label = { Text(tab.label, maxLines = 1) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("unlock_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (mode) {
                            UnlockMode.MAIN_LOGIN -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = "Main Account / War Leader Login",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "Enter the username and password set by your Admin (or your Code 1 War Leader login).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = loginUsername,
                                    onValueChange = { loginUsername = it.trim().lowercase().take(32) },
                                    label = { Text("Username") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("unlock_username_input")
                                )
                                OutlinedTextField(
                                    value = loginPassword,
                                    onValueChange = { loginPassword = it.take(72) },
                                    label = { Text("Password") },
                                    singleLine = true,
                                    visualTransformation = if (showLoginPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    trailingIcon = {
                                        IconButton(onClick = { showLoginPassword = !showLoginPassword }) {
                                            Icon(
                                                imageVector = if (showLoginPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = "Toggle password visibility"
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("unlock_password_input")
                                )
                                Button(
                                    onClick = { onUnlockWithCredentials(loginUsername, loginPassword) },
                                    enabled = !isSaving && loginUsername.length >= 3 && loginPassword.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("unlock_login_button")
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text("Unlock Access")
                                    }
                                }
                            }

                            UnlockMode.CODE_1_LEADER -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = "T1 / War Leader Join (Code 1)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "Enter your team's private T1 / War Leader Code (Code 1) to create your own appropriate username and password. Your team's stats stay completely private from all other teams.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = code1Input,
                                    onValueChange = { code1Input = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(12) },
                                    label = { Text("T1 / War Leader Code (Code 1)") },
                                    placeholder = { Text("e.g. WLOM9X2K") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("code1_input")
                                )
                                OutlinedTextField(
                                    value = newLeaderUsername,
                                    onValueChange = { newLeaderUsername = it.trim().lowercase().take(32) },
                                    label = { Text("Create Appropriate Username") },
                                    placeholder = { Text("e.g. ser_dixie (no profanity)") },
                                    singleLine = true,
                                    isError = usernameValidation is UsernameValidator.ValidationResult.Invalid,
                                    supportingText = {
                                        if (usernameValidation is UsernameValidator.ValidationResult.Invalid) {
                                            Text(usernameValidation.reason, color = MaterialTheme.colorScheme.error)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("code1_username_input")
                                )
                                OutlinedTextField(
                                    value = newLeaderPassword,
                                    onValueChange = { newLeaderPassword = it.take(72) },
                                    label = { Text("Create Your Password (8+ chars)") },
                                    singleLine = true,
                                    isError = passwordValidationError != null,
                                    supportingText = {
                                        if (passwordValidationError != null) {
                                            Text(passwordValidationError, color = MaterialTheme.colorScheme.error)
                                        }
                                    },
                                    visualTransformation = if (showNewLeaderPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    trailingIcon = {
                                        IconButton(onClick = { showNewLeaderPassword = !showNewLeaderPassword }) {
                                            Icon(
                                                imageVector = if (showNewLeaderPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = "Toggle password visibility"
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("code1_password_input")
                                )
                                OutlinedTextField(
                                    value = leaderDisplayLabel,
                                    onValueChange = { leaderDisplayLabel = it.take(60) },
                                    label = { Text("In-Game Name / Title") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        onRegisterCode1Leader(
                                            code1Input,
                                            newLeaderUsername,
                                            newLeaderPassword,
                                            leaderDisplayLabel
                                        )
                                    },
                                    enabled = !isSaving &&
                                        code1Input.length >= 6 &&
                                        usernameValidation is UsernameValidator.ValidationResult.Valid &&
                                        passwordValidationError == null &&
                                        newLeaderPassword.length >= 8,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("code1_register_button")
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text("Register War Leader & Join")
                                    }
                                }
                            }

                            UnlockMode.CODE_2_SUBMIT -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Send, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                    Text(
                                        text = "Submit Stats Only (Code 2)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Text(
                                        text = "Private Submission: Stats you submit with Code 2 go strictly to your team's War Leaders. Other players cannot see your stats.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                                OutlinedTextField(
                                    value = code2Input,
                                    onValueChange = { code2Input = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(12) },
                                    label = { Text("Stat Submission Code (Code 2)") },
                                    placeholder = { Text("e.g. SBOM4P8R") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("code2_input")
                                )
                                OutlinedTextField(
                                    value = submitterName,
                                    onValueChange = { submitterName = it.take(60) },
                                    label = { Text("Your In-Game Player Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = { onJoinCode2Submitter(code2Input, submitterName) },
                                    enabled = !isSaving && code2Input.length >= 6,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("code2_join_button")
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text("Join & Submit Stats")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Switch Google Account / Sign Out")
                }
            }
        }
    }
}
