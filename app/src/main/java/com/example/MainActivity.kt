package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.calls.IncomingCallPhase
import com.example.calls.IncomingCallUiState
import com.example.model.CommandCategory
import com.example.model.JarvisAction
import com.example.model.NavTab
import com.example.services.JarvisForegroundService
import com.example.services.WakeWordEventBus
import com.example.ui.automation.AutomationScreen
import com.example.ui.chat.AiChatScreen
import com.example.ui.components.HudPillButton
import com.example.ui.components.JarvisFloatingBottomNavBar
import com.example.ui.components.JarvisNavRail
import com.example.ui.components.JarvisTopBar
import com.example.ui.components.MicPrivacyIndicatorBadge
import com.example.ui.history.HistoryScreen
import com.example.ui.home.HomeScreen
import com.example.ui.overlay.GeminiStyleHomeScreenOverlay
import com.example.ui.overlay.OverlaySheetState
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.JarvisTheme
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.JarvisUiState
import com.example.viewmodel.JarvisViewModel

class MainActivity : ComponentActivity() {
    private var openSettingsTrigger by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openSettingsTrigger = intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) == true
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            val viewModel: JarvisViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            JarvisTheme(themeColor = uiState.settings.themeColor) {
                JarvisAppRoot(
                    viewModel = viewModel,
                    uiState = uiState,
                    openSettingsTrigger = openSettingsTrigger,
                    onConsumeOpenSettings = { openSettingsTrigger = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)) {
            openSettingsTrigger = true
        }
    }

    override fun onStart() {
        super.onStart()
        WakeWordEventBus.setAppInForeground(true)
    }

    override fun onResume() {
        super.onResume()
        WakeWordEventBus.setAppInForeground(true)
        // Refresh special permissions/telemetry when returning from Android Settings
        runCatching {
            val vm = androidx.lifecycle.ViewModelProvider(this)[JarvisViewModel::class.java]
            vm.refreshSystemStatus()
        }
    }

    override fun onStop() {
        super.onStop()
        WakeWordEventBus.setAppInForeground(false)
        JarvisForegroundService.syncOverlay(this)
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "extra_open_settings"
    }
}

@Composable
private fun JarvisAppRoot(
    viewModel: JarvisViewModel,
    uiState: JarvisUiState,
    openSettingsTrigger: Boolean,
    onConsumeOpenSettings: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: NavTab.HOME.route
    val currentTab = NavTab.entries.firstOrNull { it.route == currentRoute } ?: NavTab.HOME

    val navigateToTab: (NavTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(openSettingsTrigger) {
        if (openSettingsTrigger) {
            navigateToTab(NavTab.SETTINGS)
            onConsumeOpenSettings()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        palette.voidBackground,
                        palette.deepBackground,
                        palette.voidBackground
                    )
                )
            )
    ) {
        val useNavRail = maxWidth >= 700.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                JarvisNavRail(
                    currentTab = currentTab,
                    onSelectTab = navigateToTab
                )
            }

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    JarvisTopBar(
                        assistantState = uiState.assistantState,
                        personalityMode = uiState.settings.personalityMode,
                        language = uiState.settings.language,
                        telemetry = uiState.telemetry,
                        hasAnyApiKey = uiState.hasApiKey || uiState.hasGroqApiKey,
                        onCyclePersonalityMode = viewModel::cyclePersonalityMode,
                        onToggleLanguage = viewModel::toggleLanguage,
                        onOpenSettings = { navigateToTab(NavTab.SETTINGS) }
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        JarvisFloatingBottomNavBar(
                            currentTab = currentTab,
                            assistantState = uiState.assistantState,
                            rmsLevel = uiState.rmsLevel,
                            partialTranscript = uiState.partialTranscript,
                            wakeWordActive = uiState.wakeWordServiceRunning,
                            onMicAction = viewModel::toggleVoiceListening,
                            onSelectTab = navigateToTab
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = NavTab.HOME.route,
                        enterTransition = { fadeIn(animationSpec = tween(220)) },
                        exitTransition = { fadeOut(animationSpec = tween(180)) }
                    ) {
                        composable(NavTab.HOME.route) {
                            HomeScreen(
                                uiState = uiState,
                                onToggleVoiceListening = viewModel::toggleVoiceListening,
                                onStopSpeaking = viewModel::stopSpeaking,
                                onSelectPersonality = viewModel::setPersonalityMode,
                                onSelectVoiceProfile = viewModel::setVoiceProfile,
                                onRunAction = viewModel::executeTurnAction,
                                onCancelAction = viewModel::cancelTurnAction,
                                onReplayTurn = viewModel::replayTurnVoice,
                                onNavigateTab = navigateToTab,
                                onQuickWebSearch = { query ->
                                    viewModel.runDirectAutomation(JarvisAction.WebSearch(query))
                                },
                                onAttachImageForChat = { uri -> viewModel.attachImage(uri) },
                                onQuickToolAction = viewModel::runDirectAutomation,
                                onClearError = viewModel::clearError,
                                onPermissionDeniedMessage = viewModel::showBanner
                            )
                        }
                        composable(NavTab.AI_CHAT.route) {
                            AiChatScreen(
                                uiState = uiState,
                                onInputChange = viewModel::updateCommandInput,
                                onSendPrompt = { viewModel.submitPrompt(category = CommandCategory.AI_CHAT) },
                                onAttachImage = viewModel::attachImage,
                                onToggleVoice = viewModel::toggleVoiceListening,
                                onStopGeneration = viewModel::stopGeneration,
                                onReplayTurn = viewModel::replayTurnVoice,
                                onRegenerateTurn = viewModel::regenerateTurn,
                                onRunAction = viewModel::executeTurnAction,
                                onCancelAction = viewModel::cancelTurnAction,
                                onClearChat = viewModel::clearAllStoredData,
                                onOpenSettings = { navigateToTab(NavTab.SETTINGS) },
                                onShowBanner = viewModel::showBanner
                            )
                        }
                        composable(NavTab.AUTOMATION.route) {
                            AutomationScreen(
                                uiState = uiState,
                                onRunAction = viewModel::runDirectAutomation,
                                onSetAutomationEnabled = viewModel::setAutomationEnabled,
                                onSetConfirmSensitive = viewModel::setConfirmSensitiveActions,
                                onAddCustomCommand = viewModel::addCustomCommand,
                                onDeleteCustomCommand = viewModel::deleteCustomCommand,
                                onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
                                onOpenNotificationSettings = viewModel::openNotificationListenerSettings,
                                onOpenDndSettings = viewModel::openDndSettings
                            )
                        }
                        composable(NavTab.HISTORY.route) {
                            HistoryScreen(
                                uiState = uiState,
                                onQueryChange = viewModel::updateHistoryQuery,
                                onSelectCategory = viewModel::selectHistoryCategory,
                                onReplayTurn = viewModel::replayTurnVoice,
                                onRerunCommand = { cmd ->
                                    viewModel.submitPrompt(cmd, CommandCategory.VOICE)
                                    navigateToTab(NavTab.AI_CHAT)
                                },
                                onDeleteTurn = viewModel::deleteConversation,
                                onClearAll = viewModel::clearAllStoredData,
                                onToggleNote = viewModel::toggleNote,
                                onDeleteNote = viewModel::deleteNote,
                                onShowBanner = viewModel::showBanner
                            )
                        }
                        composable(NavTab.SETTINGS.route) {
                            SettingsScreen(
                                uiState = uiState,
                                onApiKeyChange = viewModel::updateApiKeyInput,
                                onSaveApiKey = viewModel::saveApiKey,
                                onRemoveApiKey = viewModel::removeApiKey,
                                onTestApiConnection = viewModel::testGeminiConnection,
                                onGroqKeyChange = viewModel::updateGroqApiKeyInput,
                                onSaveGroqKey = viewModel::saveGroqApiKey,
                                onRemoveGroqKey = viewModel::removeGroqApiKey,
                                onTestGroqConnection = viewModel::testGroqConnection,
                                onAutoFixAllAi = { viewModel.autoFixAllAi(showUserBanner = true) },
                                onSetAiProvider = viewModel::setAiProvider,
                                onSetGeminiModel = viewModel::setGeminiModel,
                                onSetGroqModel = viewModel::setGroqModel,
                                onSetAutoFixAiErrors = viewModel::setAutoFixAiErrors,
                                onSetStreamingEnabled = viewModel::setStreamingEnabled,
                                onSetMemoryEnabled = viewModel::setConversationMemory,
                                onSetPersonalityMode = viewModel::setPersonalityMode,
                                onSetVoiceProfile = viewModel::setVoiceProfile,
                                onSetSpecificVoice = viewModel::setSpecificTtsVoice,
                                onPreviewVoice = viewModel::previewVoice,
                                onSetVoiceResponseEnabled = viewModel::setVoiceResponseEnabled,
                                onSetPairVoiceWithMode = viewModel::setPairVoiceWithMode,
                                onSetSpeechPitch = viewModel::setSpeechPitch,
                                onSetSpeechRate = viewModel::setSpeechRate,
                                onSetWakeWordEnabled = viewModel::setWakeWordEnabled,
                                onSetSilentWakeWord = viewModel::setSilentWakeWord,
                                onSetAcceptGeminiAliasWake = viewModel::setAcceptGeminiAliasWake,
                                onSetHomeScreenOverlay = viewModel::setHomeScreenOverlayEnabled,
                                onSetHomeScreenBottomBarPinned = viewModel::setHomeScreenBottomBarPinned,
                                onSetWakeWordPhrase = viewModel::setWakeWordPhrase,
                                onSetWakeWordSensitivity = viewModel::setWakeWordSensitivity,
                                onSetAutoReturnListening = viewModel::setAutoReturnToListening,
                                onSetContinuousConversation = viewModel::setContinuousConversation,
                                onSetStartOnBoot = viewModel::setStartOnBoot,
                                onSetCallerAnnouncement = viewModel::setCallerAnnouncementEnabled,
                                onSetAutoAnswerCalls = viewModel::setAutoAnswerCallsEnabled,
                                onRequestCallScreeningRole = viewModel::createCallScreeningRoleIntent,
                                onSetHologramEnabled = viewModel::setHologramEnabled,
                                onSetThemeColor = viewModel::setThemeColor,
                                onSetDynamicWaveforms = viewModel::setDynamicWaveforms,
                                onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
                                onOpenNotificationSettings = viewModel::openNotificationListenerSettings,
                                onOpenDndSettings = viewModel::openDndSettings,
                                onOpenOverlaySettings = viewModel::openOverlaySettings,
                                onOpenDefaultAssistantSettings = viewModel::openDefaultAssistantSettings,
                                onOpenBatteryOptimizationSettings = viewModel::openBatteryOptimizationSettings,
                                onOpenAppDetailsSettings = viewModel::openAppDetailsSettings,
                                onRefreshPermissions = viewModel::refreshSystemStatus,
                                onClearAllStoredData = viewModel::clearAllStoredData,
                                onResetToDefaults = viewModel::resetSettingsToDefaults
                            )
                        }
                    }

                    // Floating Incoming Call Voice Control HUD Banner (shown only during active real call)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.incomingCallState != null,
                        enter = slideInVertically { -it } + fadeIn(),
                        exit = slideOutVertically { -it } + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        uiState.incomingCallState?.let { callState ->
                            IncomingCallHudBanner(
                                state = callState,
                                onAnswer = viewModel::answerIncomingCall,
                                onSilence = viewModel::silenceIncomingCall,
                                onReject = viewModel::rejectIncomingCall
                            )
                        }
                    }

                    // Floating HUD Status Banner
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.statusBanner != null,
                        enter = slideInVertically { -it } + fadeIn(),
                        exit = slideOutVertically { -it } + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 20.dp, vertical = 6.dp)
                    ) {
                        uiState.statusBanner?.let { msg ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.panelFillTop.copy(alpha = 0.96f))
                                    .border(1.2.dp, palette.accentPrimary, RoundedCornerShape(14.dp))
                                    .clickable { viewModel.dismissBanner() }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Opened Bottom Navigation Command Bar with Holographic Mask Core & Active Mic after "Hey JARVIS"
        BackHandler(enabled = uiState.showBottomWakeBar) {
            viewModel.dismissBottomWakeBar()
        }
        val activeTurn = uiState.activeTurn
        GeminiStyleHomeScreenOverlay(
            state = OverlaySheetState(
                isVisible = uiState.showBottomWakeBar,
                showPinnedBar = false,
                assistantState = uiState.assistantState,
                wakePhrase = uiState.settings.wakeWordPhrase,
                silentMode = uiState.settings.silentWakeWord,
                rmsLevel = uiState.rmsLevel,
                partialTranscript = uiState.partialTranscript,
                userQuery = activeTurn?.userText.orEmpty(),
                jarvisReply = activeTurn?.jarvisReply.orEmpty(),
                pendingAction = activeTurn?.pendingAction,
                actionStatus = activeTurn?.actionStatus ?: com.example.model.ActionStatus.PENDING,
                statusHint = uiState.errorMessage,
                themeColor = uiState.settings.themeColor,
                personalityMode = uiState.settings.personalityMode,
                voiceProfile = uiState.settings.voiceProfile
            ),
            inputDraft = uiState.commandInput,
            onInputDraftChange = viewModel::updateCommandInput,
            onInputFocusChanged = {},
            onSubmitText = { viewModel.submitPrompt(category = CommandCategory.VOICE) },
            onMicClick = viewModel::toggleVoiceListening,
            onStopSpeaking = viewModel::stopSpeaking,
            onReplayVoice = {
                activeTurn?.let { viewModel.replayTurnVoice(it) }
            },
            onRunPendingAction = {
                activeTurn?.let { viewModel.executeTurnAction(it) }
            },
            onCancelPendingAction = {
                activeTurn?.let { viewModel.cancelTurnAction(it) }
            },
            onOpenFullApp = {
                navigateToTab(NavTab.HOME)
                viewModel.dismissBottomWakeBar()
            },
            onOpenSettings = {
                navigateToTab(NavTab.SETTINGS)
                viewModel.dismissBottomWakeBar()
            },
            onExpandPinnedBar = viewModel::openBottomWakeBarWithMic,
            onCycleVoiceProfile = viewModel::cycleQuickVoiceProfile,
            onDismiss = viewModel::dismissBottomWakeBar,
            includeScrimDismiss = true,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Sensitive Action Explicit Confirmation Dialog
    uiState.pendingConfirmationTurn?.let { confirmTurn ->
        val action = confirmTurn.pendingAction
        if (action != null) {
            AlertDialog(
                onDismissRequest = { viewModel.cancelTurnAction(confirmTurn) },
                containerColor = palette.panelFillBottom,
                title = {
                    Text("Confirm Sensitive Action", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                },
                text = {
                    Text(
                        text = "Sir, please confirm you want JARVIS to execute: ${action.title} (${action.subtitle}).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.executeTurnAction(confirmTurn) }) {
                        Text("Confirm & Run", color = palette.accentPrimary)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.cancelTurnAction(confirmTurn) }) {
                        Text("Cancel", color = palette.danger)
                    }
                }
            )
        }
    }
}

@Composable
private fun IncomingCallHudBanner(
    state: IncomingCallUiState,
    onAnswer: () -> Unit,
    onSilence: () -> Unit,
    onReject: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("incoming_call_hud_banner")
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(listOf(palette.panelFillTop.copy(alpha = 0.98f), palette.panelFillBottom.copy(alpha = 0.98f)))
            )
            .border(1.4.dp, palette.accentPrimary, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.PhoneInTalk,
                    contentDescription = "Incoming call",
                    tint = palette.accentPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Incoming Call: ${state.callerLabel}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary
                    )
                    state.phoneNumber?.takeIf { it.isNotBlank() && it != state.callerLabel }?.let { num ->
                        Text(
                            text = num,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                }
            }
            if (state.isListeningForCommand) {
                MicPrivacyIndicatorBadge()
            }
        }

        Text(
            text = state.spokenAnnouncement,
            style = MaterialTheme.typography.bodySmall,
            color = palette.accentPrimary
        )

        if (state.lastCommandTranscript.isNotBlank()) {
            Text(
                text = "Heard: \"${state.lastCommandTranscript}\"",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        } else if (state.phase == IncomingCallPhase.RINGING_SILENCED) {
            Text(
                text = "Ringtone silenced — waiting for voice command",
                style = MaterialTheme.typography.labelSmall,
                color = palette.warning
            )
        }

        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HudPillButton(
                text = "Answer",
                testTag = "call_answer_btn",
                onClick = onAnswer,
                modifier = Modifier.weight(1f)
            )
            HudPillButton(
                text = "Silence",
                testTag = "call_silence_btn",
                onClick = onSilence,
                modifier = Modifier.weight(1f)
            )
            HudPillButton(
                text = "Reject",
                isDanger = true,
                testTag = "call_reject_btn",
                onClick = onReject,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
