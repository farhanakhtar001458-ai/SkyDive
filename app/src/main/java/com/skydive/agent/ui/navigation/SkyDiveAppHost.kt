package com.skydive.agent.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.skydive.agent.ui.components.GlassButton
import com.skydive.agent.ui.components.GlassButtonVariant
import com.skydive.agent.ui.components.GlassDialog
import com.skydive.agent.ui.components.GlassNavItem
import com.skydive.agent.ui.components.GlassNavigationBar
import com.skydive.agent.ui.components.SkyDiveAmbientBackground
import com.skydive.agent.ui.screens.HomeScreen
import com.skydive.agent.ui.screens.LiveAgentScreen
import com.skydive.agent.ui.screens.SettingsScreen
import com.skydive.agent.ui.screens.TaskHistoryScreen
import com.skydive.agent.ui.state.SkyDiveMainViewModel
import com.skydive.agent.ui.theme.SkyDiveColors
import com.skydive.agent.ui.theme.SkyDiveTheme

object SkyDiveRoutes {
    const val HOME = "home"
    const val LIVE = "live"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
}

private val NAV_ITEMS = listOf(
    GlassNavItem(SkyDiveRoutes.HOME, "Home", Icons.Rounded.Home),
    GlassNavItem(SkyDiveRoutes.LIVE, "Agent", Icons.Rounded.AutoAwesome),
    GlassNavItem(SkyDiveRoutes.HISTORY, "History", Icons.Rounded.History),
    GlassNavItem(SkyDiveRoutes.SETTINGS, "Settings", Icons.Rounded.Settings)
)

@Composable
fun SkyDiveAppHost(
    viewModel: SkyDiveMainViewModel,
    onRequestMicAndVoice: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestMediaProjection: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val secrets by viewModel.configuredSecrets.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val agentState by viewModel.agentState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val orbState by viewModel.homeOrbState.collectAsStateWithLifecycle()
    val isWhisperRec by viewModel.isWhisperRecording.collectAsStateWithLifecycle()
    val isA11yConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val isCaptureActive by viewModel.isCaptureActive.collectAsStateWithLifecycle()
    val previewJpeg by viewModel.latestPreviewJpeg.collectAsStateWithLifecycle()
    val recentTasks by viewModel.recentTasks.collectAsStateWithLifecycle()
    val allTasks by viewModel.allTasks.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val selectedDetail by viewModel.selectedHistoryDetail.collectAsStateWithLifecycle()
    val connectionTestStatus by viewModel.connectionTestStatus.collectAsStateWithLifecycle()
    val uiNotice by viewModel.uiNotice.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: SkyDiveRoutes.HOME
    val snackbarHostState = remember { SnackbarHostState() }
    var showDisclosureDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiNotice) {
        val msg = uiNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeNotice()
    }

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(SkyDiveRoutes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val requestA11yFlow: () -> Unit = {
        if (settings.accessibilityDisclosureAccepted) {
            onOpenAccessibilitySettings()
        } else {
            showDisclosureDialog = true
        }
    }

    SkyDiveTheme(accentTheme = settings.accentTheme) {
        SkyDiveAmbientBackground {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = SkyDiveRoutes.HOME,
                    enterTransition = { fadeIn() },
                    exitTransition = { fadeOut() }
                ) {
                    composable(SkyDiveRoutes.HOME) {
                        HomeScreen(
                            greeting = remember { viewModel.greetingText() },
                            connectionState = connectionState,
                            orbState = orbState,
                            rmsLevel = rmsLevel,
                            voiceState = voiceState,
                            isWhisperRecording = isWhisperRec,
                            agentState = agentState,
                            isAccessibilityConnected = isA11yConnected,
                            recentTasks = recentTasks,
                            onMicClick = onRequestMicAndVoice,
                            onSendCommand = { cmd ->
                                viewModel.submitCommand(cmd)
                                navigateTab(SkyDiveRoutes.LIVE)
                            },
                            onOpenSettings = { navigateTab(SkyDiveRoutes.SETTINGS) },
                            onOpenLiveAgent = { navigateTab(SkyDiveRoutes.LIVE) },
                            onOpenHistoryTask = { task ->
                                viewModel.openTaskDetail(task.id)
                                navigateTab(SkyDiveRoutes.HISTORY)
                            },
                            onRequestAccessibilitySetup = requestA11yFlow
                        )
                    }

                    composable(SkyDiveRoutes.LIVE) {
                        LiveAgentScreen(
                            agentState = agentState,
                            isCaptureActive = isCaptureActive,
                            previewJpeg = previewJpeg,
                            onPause = viewModel::pauseAgent,
                            onResume = viewModel::resumeAgent,
                            onStop = viewModel::stopAgent,
                            onResolveConfirmation = viewModel::resolveConfirmation
                        )
                    }

                    composable(SkyDiveRoutes.HISTORY) {
                        TaskHistoryScreen(
                            tasks = allTasks,
                            selectedFilter = historyFilter,
                            selectedDetail = selectedDetail,
                            onSelectFilter = viewModel::setHistoryFilter,
                            onOpenTask = viewModel::openTaskDetail,
                            onDismissDetail = viewModel::dismissTaskDetail,
                            onDeleteTask = viewModel::deleteTask,
                            onClearAll = viewModel::clearAllHistory
                        )
                    }

                    composable(SkyDiveRoutes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            configuredSecrets = secrets,
                            isAccessibilityConnected = isA11yConnected,
                            isCaptureActive = isCaptureActive,
                            connectionTestStatus = connectionTestStatus,
                            onProviderChange = viewModel::updateProvider,
                            onModelChange = viewModel::updateModelName,
                            onBaseUrlChange = viewModel::updateOpenAiBaseUrl,
                            onSaveSecret = viewModel::saveApiKey,
                            onTestConnection = viewModel::testProviderConnection,
                            onVoiceLanguageChange = viewModel::updateVoiceLanguage,
                            onSpeechRateChange = viewModel::updateSpeechRate,
                            onSpeakResponsesChange = viewModel::updateSpeakResponses,
                            onContinuousChange = viewModel::updateContinuousConversation,
                            onWhisperEnabledChange = viewModel::updateWhisperEnabled,
                            onWhisperBaseUrlChange = viewModel::updateWhisperBaseUrl,
                            onAccentThemeChange = viewModel::updateAccentTheme,
                            onRequestAccessibility = requestA11yFlow,
                            onToggleCaptureSession = {
                                if (isCaptureActive) viewModel.stopScreenCapture()
                                else onRequestMediaProjection()
                            },
                            onScreenshotSharingChange = viewModel::updateAllowScreenshotSharing,
                            onConfirmSensitiveChange = viewModel::updateConfirmSensitiveApps,
                            onSaveHistoryChange = viewModel::updateSaveHistory,
                            onMemoryEnabledChange = viewModel::updateMemoryEnabled,
                            onMaxStepsChange = viewModel::updateMaxSteps,
                            onTimeoutChange = viewModel::updateTaskTimeout,
                            onClearHistory = viewModel::clearAllHistory,
                            onClearSecrets = viewModel::clearAllSecrets,
                            onClearAudioCache = viewModel::clearAudioCache
                        )
                    }
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 86.dp, start = 20.dp, end = 20.dp)
                )

                GlassNavigationBar(
                    items = NAV_ITEMS,
                    selectedRoute = currentRoute,
                    onSelect = navigateTab,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp, start = 20.dp, end = 20.dp)
                )
            }

            if (showDisclosureDialog) {
                GlassDialog(
                    title = "Accessibility Service Disclosure",
                    onDismissRequest = { showDisclosureDialog = false },
                    accentBorderColor = SkyDiveColors.ElectricBlue,
                    body = {
                        Text(
                            text = "SkyDive uses Android AccessibilityService ONLY when you start a task to:\n" +
                                "• Read visible screen labels and interactive elements.\n" +
                                "• Perform taps, scrolls, back navigation, and non-password text entry.\n\n" +
                                "Privacy protections:\n" +
                                "• Password fields, OTPs, and card numbers are redacted locally.\n" +
                                "• Sending messages, deleting data, or purchases require your explicit confirmation.\n" +
                                "• Stop automation anytime from the Live Agent screen or notification bar.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    actions = {
                        GlassButton(
                            text = "Not Now",
                            variant = GlassButtonVariant.SECONDARY,
                            onClick = { showDisclosureDialog = false }
                        )
                        GlassButton(
                            text = "Continue",
                            variant = GlassButtonVariant.PRIMARY,
                            onClick = {
                                showDisclosureDialog = false
                                viewModel.acceptAccessibilityDisclosure()
                                onOpenAccessibilitySettings()
                            }
                        )
                    }
                )
            }
        }
    }
}
