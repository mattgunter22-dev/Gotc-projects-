package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutFromGoogle
import com.example.data.DiscordActivityBotService
import com.example.data.ScreenshotScannerService
import com.example.data.UserPreferencesStore
import com.example.data.WarLedgerRepository
import com.example.data.configureAppCheck
import com.example.ui.components.LanguagePickerDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalWarStrings
import com.example.ui.i18n.WarStrings
import com.example.ui.i18n.warStringsFor
import com.example.ui.screens.AccessGateScreen
import com.example.ui.screens.ActivityCheckScreen
import com.example.ui.screens.AdminConsoleScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CompareScreen
import com.example.ui.screens.PlayerDossierScreen
import com.example.ui.screens.RallyBuilderScreen
import com.example.ui.screens.RosterScreen
import com.example.ui.screens.SubmitStatsScreen
import com.example.ui.screens.TeamLobbyScreen
import com.example.ui.theme.WarLedgerTheme
import com.example.ui.viewmodel.AccessGateState
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.WarLedgerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class WarRoomTab(
    val icon: ImageVector
) {
    ROSTER(Icons.Rounded.Groups),
    SUBMIT(Icons.Rounded.AddCircleOutline),
    RALLY(Icons.Rounded.MilitaryTech),
    COMPARE(Icons.Rounded.CompareArrows),
    CHECK_IN(Icons.Rounded.FactCheck);

    fun localizedLabel(strings: WarStrings, isWarLeader: Boolean): String = when (this) {
        ROSTER -> if (isWarLeader) strings.tabRoster else strings.tabMyStats
        SUBMIT -> strings.tabSubmit
        RALLY -> strings.tabRally
        COMPARE -> strings.tabCompare
        CHECK_IN -> strings.tabCheckIn
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // CRITICAL: App Check MUST be configured before Firebase AI / Firestore / ViewModels initialize.
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )

        val prefsStore = UserPreferencesStore(applicationContext)

        setContent {
            val dimMode by prefsStore.dimModeEnabled.collectAsStateWithLifecycle(initialValue = false)
            val savedLanguageCode by prefsStore.appLanguageCode.collectAsStateWithLifecycle(initialValue = null)
            val currentLanguage = remember(savedLanguageCode) {
                AppLanguage.fromCode(savedLanguageCode)
            }
            val warStrings = remember(currentLanguage) {
                warStringsFor(currentLanguage)
            }
            var showLanguagePicker by rememberSaveable { mutableStateOf(false) }

            val scope = rememberCoroutineScope()
            val view = LocalView.current

            SideEffect {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dimMode
                controller.isAppearanceLightNavigationBars = !dimMode
            }

            CompositionLocalProvider(
                LocalAppLanguage provides currentLanguage,
                LocalWarStrings provides warStrings,
                LocalLayoutDirection provides if (currentLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                WarLedgerTheme(dimMode = dimMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        val currentUser by remember { Firebase.auth.authStateFlow() }
                            .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

                        val user = currentUser
                        if (user == null) {
                            AuthScreen(
                                onAuthSuccess = { /* authStateFlow updates automatically */ },
                                onOpenLanguagePicker = { showLanguagePicker = true }
                            )
                        } else {
                            key(user.uid) {
                                WarLedgerAuthenticatedShell(
                                    user = user,
                                    prefsStore = prefsStore,
                                    dimMode = dimMode,
                                    onToggleDimMode = {
                                        scope.launch { prefsStore.setDimMode(!dimMode) }
                                    },
                                    onOpenLanguagePicker = { showLanguagePicker = true }
                                )
                            }
                        }

                        if (showLanguagePicker) {
                            LanguagePickerDialog(
                                currentLanguage = currentLanguage,
                                onSelectLanguage = { lang ->
                                    scope.launch { prefsStore.setAppLanguageCode(lang.code) }
                                },
                                onDismiss = { showLanguagePicker = false }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WarLedgerAuthenticatedShell(
    user: FirebaseUser,
    prefsStore: UserPreferencesStore,
    dimMode: Boolean,
    onToggleDimMode: () -> Unit,
    onOpenLanguagePicker: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val strings = LocalWarStrings.current

    val viewModel: WarLedgerViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(
                    app.getString(R.string.firestore_database_id)
                )
                WarLedgerViewModel(
                    repository = WarLedgerRepository(db),
                    scanner = ScreenshotScannerService(),
                    prefs = prefsStore,
                    discordBot = DiscordActivityBotService(),
                    currentUserId = user.uid,
                    currentUserName = user.displayName.orEmpty(),
                    currentUserEmail = user.email.orEmpty()
                )
            }
        }
    )

    val gateState by viewModel.accessGateState.collectAsStateWithLifecycle()
    val adminAccountsState by viewModel.adminAccountsState.collectAsStateWithLifecycle()
    val teamsState by viewModel.teamsState.collectAsStateWithLifecycle()
    val selectedTeamId by viewModel.selectedTeamId.collectAsStateWithLifecycle()
    val activeTeam by viewModel.activeTeam.collectAsStateWithLifecycle()
    val isWarLeader by viewModel.isActiveTeamLeader.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val inspectedMemberId by viewModel.inspectedMemberId.collectAsStateWithLifecycle()
    val inspectedHistory by viewModel.inspectedMemberHistory.collectAsStateWithLifecycle()

    val filterTroop by viewModel.rosterFilterTroop.collectAsStateWithLifecycle()
    val filterTag by viewModel.rosterFilterTag.collectAsStateWithLifecycle()
    val sortOption by viewModel.rosterSort.collectAsStateWithLifecycle()
    val searchQuery by viewModel.rosterSearch.collectAsStateWithLifecycle()

    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val missionMode by viewModel.missionMode.collectAsStateWithLifecycle()
    val enemyTarget by viewModel.enemyTarget.collectAsStateWithLifecycle()
    val rallyLeaderId by viewModel.rallyLeaderId.collectAsStateWithLifecycle()
    val rallyJoinerIds by viewModel.rallyJoinerIds.collectAsStateWithLifecycle()

    val compareLeftId by viewModel.compareLeftId.collectAsStateWithLifecycle()
    val compareRightId by viewModel.compareRightId.collectAsStateWithLifecycle()
    val activityChecksState by viewModel.activityChecksState.collectAsStateWithLifecycle()
    val teamBotConfig by viewModel.teamBotConfig.collectAsStateWithLifecycle()
    val savedDiscordChannelId by viewModel.savedDiscordChannelId.collectAsStateWithLifecycle()
    val verifiedDiscordChannelName by viewModel.verifiedDiscordChannelName.collectAsStateWithLifecycle()
    val discordErrorMessage by viewModel.discordErrorMessage.collectAsStateWithLifecycle()
    val isVerifyingDiscord by viewModel.isVerifyingDiscord.collectAsStateWithLifecycle()
    val isSyncingActivityCheckId by viewModel.isSyncingActivityCheckId.collectAsStateWithLifecycle()
    val isTranslating by viewModel.isTranslating.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(WarRoomTab.ROSTER) }
    var showAdminConsole by rememberSaveable { mutableStateOf(false) }

    // Default Code-2 Submitters straight to the fast Submit tab when entering a team
    LaunchedEffect(activeTeam?.id, isWarLeader) {
        if (activeTeam != null && !isWarLeader && currentTab !in listOf(WarRoomTab.SUBMIT, WarRoomTab.ROSTER)) {
            currentTab = WarRoomTab.SUBMIT
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    val allMembers = (membersState as? UiState.Success)?.data ?: emptyList()
    val inspectedMember = remember(allMembers, inspectedMemberId) {
        allMembers.firstOrNull { it.id == inspectedMemberId }
    }
    val myExistingProfile = remember(allMembers, user.uid) {
        allMembers.firstOrNull { it.ownerUid == user.uid }
    }

    val visibleTabs = remember(isWarLeader) {
        if (isWarLeader) {
            listOf(
                WarRoomTab.ROSTER,
                WarRoomTab.SUBMIT,
                WarRoomTab.RALLY,
                WarRoomTab.COMPARE,
                WarRoomTab.CHECK_IN
            )
        } else {
            listOf(WarRoomTab.SUBMIT, WarRoomTab.ROSTER)
        }
    }
    val defaultTab = if (isWarLeader) WarRoomTab.ROSTER else WarRoomTab.SUBMIT

    // Back handling from secondary tabs back to primary tab
    val showTabs = gateState is AccessGateState.Active &&
        !showAdminConsole &&
        activeTeam != null &&
        inspectedMember == null

    if (showTabs && currentTab != defaultTab) {
        BackHandler {
            currentTab = defaultTab
        }
    }

    val topTitle = when {
        gateState !is AccessGateState.Active -> "Stat War Planning"
        showAdminConsole -> "Admin Console"
        activeTeam != null -> activeTeam?.name ?: "Stat War Planning"
        else -> "Stat War Planning"
    }

    val density = LocalDensity.current
    var containerWidthPx by remember { mutableIntStateOf(0) }
    val isExpandedWidth = with(density) { containerWidthPx.toDp() >= 600.dp }
    val useBottomBar = showTabs && !isExpandedWidth
    val useRail = showTabs && isExpandedWidth

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.width != containerWidthPx) {
                    containerWidthPx = size.width
                }
            }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = topTitle,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    actions = {
                        if (gateState is AccessGateState.Active && activeTeam != null && !showAdminConsole) {
                            IconButton(
                                onClick = { viewModel.selectTeam(null) },
                                modifier = Modifier.testTag("switch_war_room_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = strings.switchWarRoom
                                )
                            }
                        }
                        if (viewModel.isAdmin && gateState is AccessGateState.Active) {
                            IconButton(
                                onClick = { showAdminConsole = !showAdminConsole },
                                modifier = Modifier.testTag("topbar_admin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = "Admin Access Control",
                                    tint = if (showAdminConsole) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenLanguagePicker,
                            modifier = Modifier.testTag("topbar_language_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = strings.languageLabel
                            )
                        }
                        IconButton(
                            onClick = onToggleDimMode,
                            modifier = Modifier.testTag("toggle_dim_mode_button")
                        ) {
                            Icon(
                                imageVector = if (dimMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = if (dimMode) "Switch to Warm Daylight" else "Switch to Soft Dim Mode"
                            )
                        }
                        IconButton(
                            onClick = { signOutFromGoogle(credentialManager, scope) },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Logout,
                                contentDescription = strings.signOut
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (useBottomBar) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        visibleTabs.forEach { tab ->
                            val tabLabel = tab.localizedLabel(strings, isWarLeader)
                            val tabIcon = if (!isWarLeader && tab == WarRoomTab.ROSTER) Icons.Rounded.Person else tab.icon
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tabIcon, contentDescription = tabLabel) },
                                label = {
                                    Text(
                                        text = tabLabel,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        visibleTabs.forEach { tab ->
                            val tabLabel = tab.localizedLabel(strings, isWarLeader)
                            val tabIcon = if (!isWarLeader && tab == WarRoomTab.ROSTER) Icons.Rounded.Person else tab.icon
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tabIcon, contentDescription = tabLabel) },
                                label = { Text(tabLabel) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (val gate = gateState) {
                        is AccessGateState.Loading,
                        is AccessGateState.NeedsUnlock,
                        is AccessGateState.Suspended,
                        is AccessGateState.Revoked -> {
                            AccessGateScreen(
                                gateState = gate,
                                defaultDisplayName = user.displayName.orEmpty(),
                                isSaving = isSaving,
                                onUnlockWithCredentials = viewModel::unlockWithCredentials,
                                onRegisterCode1Leader = viewModel::registerWarLeaderWithCode1,
                                onJoinCode2Submitter = viewModel::joinAsSubmitterWithCode2,
                                onSignOut = { signOutFromGoogle(credentialManager, scope) }
                            )
                        }

                        is AccessGateState.Active -> {
                            when {
                                showAdminConsole && viewModel.isAdmin -> {
                                    AdminConsoleScreen(
                                        accountsState = adminAccountsState,
                                        isSaving = isSaving,
                                        onBack = { showAdminConsole = false },
                                        onCreateMainAccount = { u, p, l, n ->
                                            viewModel.adminCreateMainAccount(u, p, l, n)
                                        },
                                        onSetAccountStatus = viewModel::adminSetAccountStatus,
                                        onResetPassword = { acc, pw, unbind ->
                                            viewModel.adminResetPassword(acc, pw, unbind)
                                        },
                                        onShowMessage = viewModel::showMessage
                                    )
                                }

                                activeTeam == null -> {
                                    if (teamsState is UiState.Loading && !selectedTeamId.isNullOrBlank()) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator()
                                        }
                                    } else {
                                        val canCreate = viewModel.isAdmin || gate.access?.canCreateWarRoom() == true
                                        TeamLobbyScreen(
                                            teamsState = teamsState,
                                            isSaving = isSaving,
                                            currentUserId = user.uid,
                                            isAdmin = viewModel.isAdmin,
                                            canCreateWarRoom = canCreate,
                                            onOpenAdminConsole = { showAdminConsole = true },
                                            onCreateTeam = { name, tag -> viewModel.createTeam(name, tag) },
                                            onJoinTeam = { code -> viewModel.joinTeam(code) },
                                            onSelectTeam = { id -> viewModel.selectTeam(id) },
                                            onCopyCode = { label, code ->
                                                viewModel.showMessage("Copied $label: $code")
                                            }
                                        )
                                    }
                                }

                                inspectedMember != null -> {
                                    val canEdit = isWarLeader || inspectedMember.ownerUid == user.uid
                                    PlayerDossierScreen(
                                        member = inspectedMember,
                                        historyState = inspectedHistory,
                                        canEditOrDelete = canEdit,
                                        isTranslating = isTranslating,
                                        onTranslateNote = { note, targetLang, onResult ->
                                            viewModel.translateFreeText(note, targetLang, onResult)
                                        },
                                        onBack = { viewModel.inspectMember(null) },
                                        onEdit = {
                                            viewModel.loadProfileForEdit(inspectedMember)
                                            viewModel.inspectMember(null)
                                            currentTab = WarRoomTab.SUBMIT
                                        },
                                        onCompare = {
                                            if (isWarLeader) {
                                                viewModel.setCompareLeft(inspectedMember.id)
                                                viewModel.inspectMember(null)
                                                currentTab = WarRoomTab.COMPARE
                                            } else {
                                                viewModel.showMessage("Player comparison is available to War Leaders (Code 1).")
                                            }
                                        },
                                        onDelete = {
                                            viewModel.deleteMember(inspectedMember.id)
                                        }
                                    )
                                }

                                else -> {
                                    val team = activeTeam!!
                                    when (currentTab) {
                                        WarRoomTab.ROSTER -> {
                                            RosterScreen(
                                                team = team,
                                                isWarLeader = isWarLeader,
                                                isTeamCreator = team.leaderUid == user.uid,
                                                isSaving = isSaving,
                                                membersState = membersState,
                                                filterTroop = filterTroop,
                                                filterTag = filterTag,
                                                sortOption = sortOption,
                                                searchQuery = searchQuery,
                                                onFilterTroopChange = viewModel::setRosterFilterTroop,
                                                onFilterTagChange = viewModel::setRosterFilterTag,
                                                onSortChange = viewModel::setRosterSort,
                                                onSearchChange = viewModel::setRosterSearch,
                                                onInspectMember = { m -> viewModel.inspectMember(m.id) },
                                                onNavigateToSubmit = { currentTab = WarRoomTab.SUBMIT },
                                                onCopyCode = { label, code ->
                                                    viewModel.showMessage("Copied $label: $code")
                                                },
                                                onRotateCode = viewModel::rotateTeamCode,
                                                onLeaveTeam = { viewModel.leaveTeam(team.id) }
                                            )
                                        }
                                        WarRoomTab.SUBMIT -> {
                                            SubmitStatsScreen(
                                                teamId = team.id,
                                                defaultTag = team.allegianceTag,
                                                formState = formState,
                                                scanState = scanState,
                                                isSaving = isSaving,
                                                myExistingProfile = myExistingProfile,
                                                onUpdateForm = viewModel::updateForm,
                                                onPickAreaScreenshots = { area, uris ->
                                                    viewModel.setAreaScreenshots(context, area, uris)
                                                },
                                                onSetSingleSlotScreenshot = { area, idx, uri ->
                                                    viewModel.setSingleSlotScreenshot(context, area, idx, uri)
                                                },
                                                onScanArea = { area ->
                                                    viewModel.scanArea(context, area)
                                                },
                                                onScanAllAreas = {
                                                    viewModel.scanAllAttachedAreas(context)
                                                },
                                                onPasteImport = viewModel::importPastedText,
                                                onLoadExistingProfile = viewModel::loadProfileForEdit,
                                                onResetForm = { viewModel.resetSubmitForm(team.allegianceTag) },
                                                onSubmit = {
                                                    viewModel.submitCurrentForm {
                                                        currentTab = WarRoomTab.ROSTER
                                                    }
                                                }
                                            )
                                        }
                                        WarRoomTab.RALLY -> {
                                            RallyBuilderScreen(
                                                members = allMembers,
                                                missionMode = missionMode,
                                                enemyTarget = enemyTarget,
                                                selectedLeaderId = rallyLeaderId,
                                                selectedJoinerIds = rallyJoinerIds,
                                                onMissionModeChange = viewModel::setMissionMode,
                                                onEnemyTargetChange = viewModel::setEnemyTarget,
                                                onSelectLeader = viewModel::setRallyLeader,
                                                onToggleJoiner = viewModel::toggleRallyJoiner,
                                                onClearJoiners = viewModel::clearRallySquad
                                            )
                                        }
                                        WarRoomTab.COMPARE -> {
                                            CompareScreen(
                                                members = allMembers,
                                                leftMemberId = compareLeftId,
                                                rightMemberId = compareRightId,
                                                onSelectLeft = viewModel::setCompareLeft,
                                                onSelectRight = viewModel::setCompareRight
                                            )
                                        }
                                        WarRoomTab.CHECK_IN -> {
                                            ActivityCheckScreen(
                                                team = team,
                                                members = allMembers,
                                                activityChecksState = activityChecksState,
                                                teamBotConfig = teamBotConfig,
                                                isBotConfigured = viewModel.isDiscordBotConfigured,
                                                discordTokenIssue = viewModel.discordBotTokenIssue,
                                                savedChannelId = savedDiscordChannelId,
                                                verifiedChannelName = verifiedDiscordChannelName,
                                                discordErrorMessage = discordErrorMessage,
                                                isVerifyingChannel = isVerifyingDiscord,
                                                isSaving = isSaving,
                                                isTranslating = isTranslating,
                                                syncingCheckId = isSyncingActivityCheckId,
                                                onDismissDiscordError = viewModel::clearDiscordError,
                                                onVerifyChannel = viewModel::verifyDiscordChannel,
                                                onTranslatePost = { title, post, slots, targetLang, bilingual, onResult ->
                                                    viewModel.translateDiscordPostDraft(
                                                        title = title,
                                                        postMessage = post,
                                                        slots = slots,
                                                        targetLanguage = targetLang,
                                                        bilingual = bilingual,
                                                        onResult = onResult
                                                    )
                                                },
                                                onSaveTeamSpecs = { chId, title, post, slots ->
                                                    viewModel.saveTeamDiscordBotSpecs(chId, title, post, slots)
                                                },
                                                onPostActivityCheck = { chId, title, notes, slots, onDone ->
                                                    viewModel.postDiscordActivityCheck(chId, title, notes, slots, onDone)
                                                },
                                                onEditActivityCheck = { check, title, post, slots, onDone ->
                                                    viewModel.editPostedActivityCheck(check, title, post, slots, onDone)
                                                },
                                                onSyncActivityCheck = viewModel::syncDiscordActivityCheck,
                                                onToggleStatus = viewModel::toggleActivityCheckStatus,
                                                onDeleteActivityCheck = viewModel::deleteActivityCheck,
                                                onShowMessage = viewModel::showMessage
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
    }
}
