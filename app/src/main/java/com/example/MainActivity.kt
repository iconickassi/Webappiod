package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.IdeDestination
import com.example.ui.IdeViewModel
import com.example.ui.screens.AiOpsScreen
import com.example.ui.screens.EnterpriseStudioScreen
import com.example.ui.screens.OmaDashboardScreen
import com.example.ui.screens.OperatorScreen
import com.example.ui.screens.VaultLockScreen
import com.example.ui.screens.WebBridgeScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.engine.integrations.AutonomousDevOpsEngine
import com.example.engine.security.SovereignBiometricManager
import com.example.engine.telemetry.SovereignNotificationManager
import com.example.ui.components.GitHubApkWorkflowPromptDialog
import com.example.ui.theme.AegisIdeTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : FragmentActivity() {
    private val pendingNotificationRoute = MutableStateFlow<Pair<String, Long>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractNotificationRoute(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val viewModel: IdeViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val notifRoute by pendingNotificationRoute.collectAsStateWithLifecycle()
            LaunchedEffect(notifRoute) {
                notifRoute?.let { (target, alertId) ->
                    viewModel.handleSystemNotificationRoute(target, alertId)
                    pendingNotificationRoute.value = null
                }
            }
            AegisIdeTheme(design = settings.design) {
                AegisIdeApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractNotificationRoute(intent)
    }

    private fun extractNotificationRoute(intent: Intent?) {
        val target = intent?.getStringExtra(SovereignNotificationManager.EXTRA_NAV_TARGET) ?: return
        val alertId = intent.getLongExtra(SovereignNotificationManager.EXTRA_ALERT_ID, 0L)
        pendingNotificationRoute.value = target to alertId
        intent.removeExtra(SovereignNotificationManager.EXTRA_NAV_TARGET)
    }
}

@Composable
fun AegisIdeApp(viewModel: IdeViewModel) {
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val selectedAccountId by viewModel.selectedAccountId.collectAsStateWithLifecycle()
    val workforce by viewModel.workforce.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val selectedProjectId by viewModel.selectedProjectId.collectAsStateWithLifecycle()
    val files by viewModel.projectFiles.collectAsStateWithLifecycle()
    val operatorMessages by viewModel.operatorMessages.collectAsStateWithLifecycle()
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    val snapshots by viewModel.snapshots.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val cryptoLedger by viewModel.cryptoLedger.collectAsStateWithLifecycle()
    val ledgerVerification by viewModel.ledgerVerification.collectAsStateWithLifecycle()
    val ledgerStorageMetrics by viewModel.ledgerStorageMetrics.collectAsStateWithLifecycle()
    val boilerplateTemplates by viewModel.boilerplateTemplates.collectAsStateWithLifecycle()
    val projectTasks by viewModel.projectTasks.collectAsStateWithLifecycle()
    val accountTasks by viewModel.accountTasks.collectAsStateWithLifecycle()
    val accountOpsRuns by viewModel.accountOpsRuns.collectAsStateWithLifecycle()
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val vaultAuthError by viewModel.vaultAuthError.collectAsStateWithLifecycle()
    val vaultLockoutUntilMs by viewModel.vaultLockoutUntilMs.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val savedDesign by viewModel.savedDesign.collectAsStateWithLifecycle()
    val hasUnsavedDesignChanges by viewModel.hasUnsavedDesignChanges.collectAsStateWithLifecycle()
    val isAutoSavingDesign by viewModel.isAutoSavingDesign.collectAsStateWithLifecycle()
    val webState by viewModel.webServerState.collectAsStateWithLifecycle()
    val editorBuffer by viewModel.editorBuffer.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val terminalLogs by viewModel.terminalLogs.collectAsStateWithLifecycle()
    val previewHtml by viewModel.previewHtml.collectAsStateWithLifecycle()
    val previewConsole by viewModel.previewConsole.collectAsStateWithLifecycle()
    val isOperatorBusy by viewModel.isOperatorBusy.collectAsStateWithLifecycle()
    val discoveredModels by viewModel.discoveredModels.collectAsStateWithLifecycle()
    val discoveryStatus by viewModel.discoveryStatus.collectAsStateWithLifecycle()
    val githubRepos by viewModel.githubRepos.collectAsStateWithLifecycle()
    val githubStatus by viewModel.githubStatus.collectAsStateWithLifecycle()
    val isGithubBusy by viewModel.isGithubBusy.collectAsStateWithLifecycle()
    val aiOpsPolicy by viewModel.aiOpsPolicy.collectAsStateWithLifecycle()
    val githubAccounts by viewModel.githubAccounts.collectAsStateWithLifecycle()
    val connectedPlatforms by viewModel.connectedPlatforms.collectAsStateWithLifecycle()
    val opsRuns by viewModel.opsRuns.collectAsStateWithLifecycle()
    val githubBranches by viewModel.githubBranches.collectAsStateWithLifecycle()
    val githubPullRequests by viewModel.githubPullRequests.collectAsStateWithLifecycle()
    val githubWorkflowRuns by viewModel.githubWorkflowRuns.collectAsStateWithLifecycle()
    val githubIssues by viewModel.githubIssues.collectAsStateWithLifecycle()
    val isOpsBusy by viewModel.isOpsBusy.collectAsStateWithLifecycle()
    val opsLiveStatus by viewModel.opsLiveStatus.collectAsStateWithLifecycle()
    val runtimeAssets by viewModel.runtimeAssets.collectAsStateWithLifecycle()
    val ggufScanResult by viewModel.ggufScanResult.collectAsStateWithLifecycle()
    val detectedGgufModels by viewModel.detectedGgufModels.collectAsStateWithLifecycle()
    val activeBridgeModel by viewModel.activeBridgeModel.collectAsStateWithLifecycle()
    val modelSwitchHistory by viewModel.modelSwitchHistory.collectAsStateWithLifecycle()
    val isScanningGgufFolder by viewModel.isScanningGgufFolder.collectAsStateWithLifecycle()
    val aiTraces by viewModel.aiTraces.collectAsStateWithLifecycle()
    val backupExports by viewModel.backupExports.collectAsStateWithLifecycle()
    val isRuntimeBusy by viewModel.isRuntimeBusy.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()
    val latestBackupShareUri by viewModel.latestBackupShareUri.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val omaMemories by viewModel.omaMemories.collectAsStateWithLifecycle()
    val omaMessages by viewModel.omaMessages.collectAsStateWithLifecycle()
    val agentCommandLogs by viewModel.agentCommandLogs.collectAsStateWithLifecycle()
    val agentStatusLogs by viewModel.agentStatusLogs.collectAsStateWithLifecycle()
    val isPlatformSaving by viewModel.isPlatformSaving.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val unreadNotificationCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val isOmaBusy by viewModel.isOmaBusy.collectAsStateWithLifecycle()
    val hasNotificationPermission by viewModel.hasNotificationPermission.collectAsStateWithLifecycle()
    val omaPendingNavigation by viewModel.omaPendingNavigation.collectAsStateWithLifecycle()
    val systemResources by viewModel.systemResources.collectAsStateWithLifecycle()
    val isResourceMonitorPaused by viewModel.isResourceMonitorPaused.collectAsStateWithLifecycle()
    val networkEgress by viewModel.networkEgressSnapshot.collectAsStateWithLifecycle()
    val pendingApkWorkflowPrompt by viewModel.pendingApkWorkflowPrompt.collectAsStateWithLifecycle()
    val isAutoSetupRunning by viewModel.isAutoSetupRunning.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val fragmentActivity = context as? FragmentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val biometricReport = remember(context) { SovereignBiometricManager.checkAvailability(context) }

    val activeAutonomousWorkers = (if (isOmaBusy) 1 else 0) +
        (if (isOperatorBusy) 1 else 0) +
        (if (isOpsBusy) 1 else 0) +
        (if (isScanningGgufFolder) 1 else 0) +
        (if (isBackupBusy) 1 else 0)

    fun runWithSensitiveBiometricGate(
        actionLabel: String,
        subtitle: String,
        onAuthorized: () -> Unit
    ) {
        if (settings.biometricGateSensitiveSettings && biometricReport.state.canAuthenticate && fragmentActivity != null) {
            SovereignBiometricManager.authenticate(
                activity = fragmentActivity,
                title = "Zero-Trust Verification Required",
                subtitle = subtitle,
                description = "Verify your Samsung fingerprint, face, or device PIN to authorize: $actionLabel",
                onSuccess = {
                    viewModel.recordBiometricAudit(actionLabel, "ALLOW", "BiometricPrompt verified $actionLabel")
                    onAuthorized()
                },
                onError = { err ->
                    viewModel.recordBiometricAudit(actionLabel, "DENY", err)
                    viewModel.showMessage("Biometric verification blocked: $err")
                },
                onCancelled = {
                    viewModel.showMessage("Cancelled: $actionLabel requires biometric confirmation")
                }
            )
        } else {
            onAuthorized()
        }
    }

    var currentDestination by rememberSaveable { mutableStateOf(IdeDestination.OMA) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(omaPendingNavigation) {
        omaPendingNavigation?.let { target ->
            currentDestination = target
            viewModel.consumeOmaPendingNavigation()
        }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    // Auto-save dirty workspace/settings & auto-lock Sovereign Vault when app moves to background
    DisposableEffect(
        lifecycleOwner,
        settings.vaultLockEnabled,
        settings.biometricGateAppEntry,
        settings.vaultAutoLockOnBackground
    ) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.autoSaveOnBackground()
                if ((settings.vaultLockEnabled || settings.biometricGateAppEntry) && settings.vaultAutoLockOnBackground) {
                    viewModel.lockVaultNow()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasPassphraseGate = settings.vaultLockEnabled && settings.vaultPassphraseHash.isNotBlank()
    val hasBiometricGate = settings.biometricGateAppEntry && biometricReport.state.canAuthenticate
    val requiresVaultUnlock = (hasPassphraseGate || hasBiometricGate) && !isVaultUnlocked
    if (requiresVaultUnlock) {
        val canUseBiometricPrompt = (settings.biometricGateAppEntry || settings.vaultDeviceCredentialEnabled) &&
            biometricReport.state.canAuthenticate && fragmentActivity != null
        VaultLockScreen(
            operatorName = settings.vaultOperatorName,
            authError = vaultAuthError,
            lockoutUntilMs = vaultLockoutUntilMs,
            hasPassphraseConfigured = hasPassphraseGate,
            canUseBiometricPrompt = canUseBiometricPrompt,
            biometricStatusLabel = biometricReport.state.label,
            autoTriggerBiometric = settings.biometricGateAppEntry && canUseBiometricPrompt,
            onUnlockWithPassphrase = viewModel::unlockVaultWithPassphrase,
            onRequestBiometricUnlock = {
                val act = fragmentActivity
                if (act != null) {
                    SovereignBiometricManager.authenticate(
                        activity = act,
                        title = "Unlock Aegis Sovereign IDE",
                        subtitle = "Zero-Trust App Entry Authentication",
                        description = "Verify your Samsung fingerprint, face, or device PIN to unlock local workspaces and encrypted credentials.",
                        onSuccess = {
                            viewModel.unlockVaultWithBiometrics()
                        },
                        onError = { err ->
                            viewModel.recordBiometricAudit("APP_ENTRY_UNLOCK", "DENY", err)
                            viewModel.showMessage("Biometric unlock failed: $err")
                        },
                        onCancelled = {
                            // User can retry via button or enter passphrase if configured
                        }
                    )
                }
            }
        )
        return
    }

    BackHandler(enabled = currentDestination != IdeDestination.OMA) {
        currentDestination = IdeDestination.OMA
    }

    // Android 13+ POST_NOTIFICATIONS runtime permission launcher (graceful fallback if denied)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshNotificationPermissionState()
        viewModel.showMessage(
            if (granted) "Android system notifications enabled for OMa & security alerts"
            else "System banners declined — in-app Notification Center remains active"
        )
    }

    // Zero-permission multi-file upload launcher for Operator Chat
    val multiFileUploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.attachUploadedFiles(uris)
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importFileFromUri(it) }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let { viewModel.exportProjectZipToUri(it) }
    }

    // Zero-permission SAF document creator for Cryptographic Audit Ledger Archive & Prune/Wipe ZIP
    val ledgerArchiveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let { viewModel.executeLedgerArchiveToUri(it) }
    }

    // Zero-permission SAF multi-file picker for direct .gguf, .py, and runtime script upload
    val runtimeAssetUploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.uploadLocalRuntimeFiles(uris)
    }

    // Zero-permission SAF folder picker for dedicated Samsung phone backup folder
    val samsungBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let { viewModel.bindSamsungBackupFolder(it) }
    }

    // Zero-permission SAF folder picker for local .gguf models directory
    val ggufModelsFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let { viewModel.bindGgufModelsFolder(it) }
    }

    val activeAccount = accounts.find { it.id == selectedAccountId }
    val activeProject = projects.find { it.id == selectedProjectId }
    val activeProjectName = activeProject?.name ?: "Workspace"

    val navItems = listOf(
        Triple(IdeDestination.OMA, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
        Triple(IdeDestination.OPERATOR, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
        Triple(IdeDestination.WORKSPACE, Icons.Filled.Code, Icons.Outlined.Code),
        Triple(IdeDestination.AI_OPS, Icons.Filled.PrecisionManufacturing, Icons.Outlined.PrecisionManufacturing),
        Triple(IdeDestination.ENTERPRISE, Icons.Filled.Hub, Icons.Outlined.Hub)
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 820.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { (dest, filledIcon, outlinedIcon) ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = { Icon(if (selected) filledIcon else outlinedIcon, contentDescription = dest.label) },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { (dest, filledIcon, outlinedIcon) ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = { Icon(if (selected) filledIcon else outlinedIcon, contentDescription = dest.label) },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentDestination) {
                        IdeDestination.OMA -> OmaDashboardScreen(
                            activeAccount = activeAccount,
                            projects = projects,
                            activeProject = activeProject,
                            projectTasks = projectTasks,
                            accountTasks = accountTasks,
                            accountOpsRuns = accountOpsRuns,
                            workforce = workforce,
                            gitAccounts = githubAccounts,
                            platforms = connectedPlatforms,
                            detectedGgufModels = detectedGgufModels,
                            activeBridgeModel = activeBridgeModel,
                            ledgerVerification = ledgerVerification,
                            webState = webState,
                            settings = settings,
                            omaMemories = omaMemories,
                            omaMessages = omaMessages,
                            agentCommandLogs = agentCommandLogs,
                            agentStatusLogs = agentStatusLogs,
                            notifications = notifications,
                            unreadNotificationCount = unreadNotificationCount,
                            isOmaBusy = isOmaBusy,
                            isPlatformSaving = isPlatformSaving,
                            hasUnsavedChanges = editorBuffer.isDirty || hasUnsavedDesignChanges,
                            hasNotificationPermission = hasNotificationPermission,
                            systemResources = systemResources,
                            isResourceMonitorPaused = isResourceMonitorPaused,
                            activeAutonomousWorkers = activeAutonomousWorkers,
                            onToggleResourceMonitorPaused = viewModel::toggleResourceMonitorPaused,
                            networkEgress = networkEgress,
                            onRefreshNetworkEgress = viewModel::refreshNetworkEgressTelemetry,
                            onResetNetworkEgress = viewModel::resetNetworkEgressCounters,
                            onEngageAirGapFromEgress = viewModel::engageAirGapFromEgressMonitor,
                            onUpdateEgressAlertThreshold = viewModel::updateEgressAlertThreshold,
                            isAutoSetupRunning = isAutoSetupRunning,
                            onRunAiAutoSetup = viewModel::triggerAiAutoSetup,
                            onNotify = viewModel::showMessage,
                            onSendCommand = viewModel::sendOmaCommand,
                            onClearChat = viewModel::clearOmaChat,
                            onSavePlatformWide = { viewModel.savePlatformWide("OMA_DASHBOARD_SAVE") },
                            onClearCommandLogs = viewModel::clearAgentCommandLogs,
                            onClearStatusLogs = viewModel::clearAgentStatusLogs,
                            onSaveMemory = viewModel::saveOmaMemory,
                            onToggleMemoryPinned = viewModel::toggleOmaMemoryPinned,
                            onDeleteMemory = viewModel::deleteOmaMemory,
                            onUpdateOmaSettings = viewModel::updateOmaSettings,
                            onUpdateNotificationSettings = viewModel::updateNotificationSettings,
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onSendTestNotification = viewModel::sendTestNotification,
                            onSendTestAlert = viewModel::sendTestAlertByType,
                            onMarkNotificationRead = viewModel::markNotificationRead,
                            onMarkAllNotificationsRead = viewModel::markAllNotificationsRead,
                            onDeleteNotification = viewModel::deleteNotification,
                            onClearAllNotifications = viewModel::clearAllNotifications,
                            onSaveCustomPreset = viewModel::saveCustomColorPreset,
                            onApplyCustomPreset = viewModel::applyCustomColorPreset,
                            onClearCustomPreset = viewModel::clearCustomColorPreset,
                            onUpdateAutoSaveOnChange = viewModel::updateAutoSaveOnChange,
                            onNavigateToTarget = { target ->
                                currentDestination = when (target.uppercase()) {
                                    "OPERATOR" -> IdeDestination.OPERATOR
                                    "WORKSPACE" -> IdeDestination.WORKSPACE
                                    "AI_OPS" -> IdeDestination.AI_OPS
                                    "WEB_BRIDGE" -> IdeDestination.WEB_BRIDGE
                                    "ENTERPRISE" -> IdeDestination.ENTERPRISE
                                    else -> IdeDestination.OMA
                                }
                            }
                        )

                        IdeDestination.OPERATOR -> OperatorScreen(
                            accounts = accounts,
                            activeAccount = activeAccount,
                            projects = projects,
                            activeProject = activeProject,
                            projectTasks = projectTasks,
                            workforce = workforce,
                            messages = operatorMessages,
                            pendingAttachments = pendingAttachments,
                            previewHtml = previewHtml,
                            previewConsole = previewConsole,
                            settings = settings,
                            detectedGgufModels = detectedGgufModels,
                            activeBridgeModel = activeBridgeModel,
                            isBusy = isOperatorBusy,
                            onSelectGgufModel = viewModel::selectGgufModelForBridge,
                            onToggleGgufAutoSwitch = viewModel::setGgufAutoSwitch,
                            onSelectAccount = viewModel::selectAccount,
                            onSelectProject = viewModel::selectProject,
                            onCreateProject = viewModel::createProject,
                            onCreateContainerizedProject = { name, desc, tmpl, cat, container, vibe ->
                                viewModel.createProject(name, desc, tmpl, cat, container, vibe)
                            },
                            boilerplateTemplates = boilerplateTemplates,
                            onCreateProjectFromTemplate = { name, desc, tmplId, cat, container, vibe ->
                                viewModel.createProjectFromBoilerplateTemplate(name, desc, tmplId, cat, container, vibe)
                            },
                            onSelectVibeMode = viewModel::setActiveProjectVibeMode,
                            onUpdateProjectContainer = viewModel::updateActiveProjectContainer,
                            onAddTask = viewModel::upsertProjectTask,
                            onUpdateTaskStatus = viewModel::updateTaskStatus,
                            onDeleteTask = viewModel::deleteProjectTask,
                            onRunTaskWithAi = viewModel::dispatchTaskToOperator,
                            onLockVaultNow = viewModel::lockVaultNow,
                            onPickUploadFiles = { multiFileUploadLauncher.launch(arrayOf("*/*")) },
                            onRemoveAttachment = viewModel::removePendingAttachment,
                            onSendCommand = viewModel::sendOperatorCommand,
                            onApplyPatches = viewModel::applyOperatorPatches,
                            onRevertPatches = viewModel::revertOperatorPatches,
                            onRefreshPreview = viewModel::refreshPreview,
                            onPreviewConsoleLog = viewModel::appendPreviewConsole,
                            onOpenInIde = { currentDestination = IdeDestination.WORKSPACE },
                            onGenerateHandoff = {
                                viewModel.generateHandoffBrief()
                                currentDestination = IdeDestination.WORKSPACE
                            }
                        )

                        IdeDestination.WORKSPACE -> WorkspaceScreen(
                            projects = projects,
                            selectedProjectId = selectedProjectId,
                            files = files,
                            buffer = editorBuffer,
                            diagnostics = diagnostics,
                            terminalLogs = terminalLogs,
                            previewHtml = previewHtml,
                            previewConsole = previewConsole,
                            settings = settings,
                            webServerLive = webState.isRunning,
                            onSelectProject = viewModel::selectProject,
                            onCreateProject = viewModel::createProject,
                            boilerplateTemplates = boilerplateTemplates,
                            onCreateProjectFromTemplate = { name, desc, tmplId, cat, container, vibe ->
                                viewModel.createProjectFromBoilerplateTemplate(name, desc, tmplId, cat, container, vibe)
                            },
                            onOpenFile = viewModel::openFile,
                            onCreateFile = viewModel::createNewFile,
                            onDeleteFile = viewModel::deleteFile,
                            onContentChange = viewModel::updateEditorContent,
                            onInsertSnippet = viewModel::insertEditorSnippet,
                            onUndo = viewModel::undoEditor,
                            onRedo = viewModel::redoEditor,
                            onSave = viewModel::saveActiveFile,
                            onFormat = viewModel::formatActiveFile,
                            onCommitSnapshot = viewModel::commitSnapshot,
                            onRunTerminalCommand = viewModel::runTerminalCommand,
                            onRefreshPreview = viewModel::refreshPreview,
                            onPreviewConsoleLog = viewModel::appendPreviewConsole
                        )

                        IdeDestination.AI_OPS -> AiOpsScreen(
                            activeAccount = activeAccount,
                            activeProject = activeProject,
                            workforce = workforce,
                            settings = settings,
                            policy = aiOpsPolicy,
                            githubAccounts = githubAccounts,
                            platforms = connectedPlatforms,
                            opsRuns = opsRuns,
                            branches = githubBranches,
                            pullRequests = githubPullRequests,
                            workflowRuns = githubWorkflowRuns,
                            issues = githubIssues,
                            isBusy = isOpsBusy,
                            liveStatus = opsLiveStatus,
                            onAssignGitHubAccountToProject = viewModel::assignGitHubAccountToActiveProject,
                            onUpdatePolicy = viewModel::updateAiOpsPolicy,
                            onToggleFreeze = viewModel::toggleEmergencyFreeze,
                            onSavePlatform = viewModel::upsertConnectedPlatform,
                            onDeletePlatform = viewModel::deleteConnectedPlatform,
                            onProbePlatform = viewModel::probeConnectedPlatform,
                            onDispatchPlatform = viewModel::dispatchConnectedPlatform,
                            onLaunchPlaybook = viewModel::launchOpsPlaybook,
                            onApproveRun = viewModel::approveOpsRun,
                            onRejectRun = viewModel::rejectOpsRun,
                            onClearRuns = viewModel::clearOpsRuns,
                            onGenerateCiWorkflow = {
                                viewModel.generateCiWorkflowFile()
                                currentDestination = IdeDestination.WORKSPACE
                            },
                            onRefreshGitHubTelemetry = viewModel::refreshGitHubDevOpsTelemetry,
                            onDispatchWorkflow = viewModel::dispatchGitHubWorkflow,
                            onHandoffIssueToOperator = { issue ->
                                viewModel.handoffIssueToOperator(issue)
                                currentDestination = IdeDestination.OPERATOR
                            }
                        )

                        IdeDestination.WEB_BRIDGE -> WebBridgeScreen(
                            webState = webState,
                            settings = settings,
                            onToggleServer = viewModel::toggleWebServer,
                            onRebindServer = viewModel::restartWebServerWithConfig,
                            onRotateToken = viewModel::rotateWebToken,
                            onActivateKillSwitch = viewModel::activateKillSwitch,
                            onNotify = viewModel::showMessage
                        )

                        IdeDestination.ENTERPRISE -> EnterpriseStudioScreen(
                            accounts = accounts,
                            activeAccount = activeAccount,
                            projects = projects,
                            activeProject = activeProject,
                            workforce = workforce,
                            settings = settings,
                            snapshots = snapshots,
                            auditLogs = auditLogs,
                            cryptoLedger = cryptoLedger,
                            ledgerVerification = ledgerVerification,
                            ledgerStorageMetrics = ledgerStorageMetrics,
                            boilerplateTemplates = boilerplateTemplates,
                            runtimeAssets = runtimeAssets,
                            ggufScanResult = ggufScanResult,
                            detectedGgufModels = detectedGgufModels,
                            activeBridgeModel = activeBridgeModel,
                            modelSwitchHistory = modelSwitchHistory,
                            isScanningGgufFolder = isScanningGgufFolder,
                            aiTraces = aiTraces,
                            backupExports = backupExports,
                            isRuntimeBusy = isRuntimeBusy,
                            isBackupBusy = isBackupBusy,
                            hasShareableArchive = latestBackupShareUri != null,
                            githubAccounts = githubAccounts,
                            githubRepos = githubRepos,
                            githubStatus = githubStatus,
                            isGithubBusy = isGithubBusy,
                            discoveredModels = discoveredModels,
                            discoveryStatus = discoveryStatus,
                            onSelectAccount = viewModel::selectAccount,
                            onCreateAccount = viewModel::createAccount,
                            onDeleteAccount = viewModel::deleteAccount,
                            onAddWorkforceAgent = viewModel::addWorkforceAgent,
                            onUpdateWorkforceAgent = viewModel::updateWorkforceAgent,
                            onToggleWorkforceAgent = viewModel::toggleWorkforceAgent,
                            onDeleteWorkforceAgent = viewModel::deleteWorkforceAgent,
                            onPickGgufFolder = { ggufModelsFolderLauncher.launch(null) },
                            onRescanGgufFolder = { viewModel.rescanGgufFolder() },
                            onSelectGgufModel = viewModel::selectGgufModelForBridge,
                            onToggleGgufAutoSwitch = viewModel::setGgufAutoSwitch,
                            onUploadLocalRuntimeFiles = { runtimeAssetUploadLauncher.launch(arrayOf("*/*")) },
                            onActivateRuntimeAsset = viewModel::activateRuntimeAsset,
                            onDeleteRuntimeAsset = viewModel::deleteRuntimeAsset,
                            onSaveHeavyAiControls = viewModel::updateHeavyAiControls,
                            onSaveBackupSchedule = viewModel::saveBackupScheduleConfig,
                            onPickSamsungBackupFolder = { samsungBackupFolderLauncher.launch(null) },
                            onExportTracesNow = { viewModel.exportTracesBackupNow() },
                            onTriggerWorkManagerNow = viewModel::triggerWorkManagerBackupNow,
                            onShareLatestToProtonMail = {
                                val existingUri = latestBackupShareUri
                                if (existingUri != null) {
                                    launchProtonMailBackupShare(context, settings.backupEmailRecipient, existingUri)
                                } else {
                                    viewModel.exportTracesBackupNow { uri ->
                                        launchProtonMailBackupShare(context, settings.backupEmailRecipient, uri)
                                    }
                                }
                            },
                            onClearAiTraces = viewModel::clearAiTraces,
                            onSaveGitHubAccount = { account ->
                                runWithSensitiveBiometricGate(
                                    actionLabel = "SAVE_GIT_CREDENTIAL",
                                    subtitle = "Modify Encrypted Git Account"
                                ) {
                                    viewModel.upsertGitHubAccount(account)
                                }
                            },
                            onDeleteGitHubAccount = { accountId ->
                                runWithSensitiveBiometricGate(
                                    actionLabel = "DELETE_GIT_CREDENTIAL",
                                    subtitle = "Remove Stored Git Account"
                                ) {
                                    viewModel.deleteGitHubAccount(accountId)
                                }
                            },
                            onVerifyGitHubAccount = viewModel::verifyGitHubAccount,
                            onAssignGitHubAccountToProject = viewModel::assignGitHubAccountToActiveProject,
                            onAssignGitHubAccountForProject = viewModel::assignGitHubAccountToProject,
                            onReEncryptAllTokens = {
                                runWithSensitiveBiometricGate(
                                    actionLabel = "RESEAL_ALL_TOKENS",
                                    subtitle = "Re-Seal All Encrypted Credentials"
                                ) {
                                    viewModel.reEncryptAllStoredTokens()
                                }
                            },
                            onSaveGithubConfig = viewModel::saveGithubConfig,
                            onVerifyGithub = viewModel::verifyGitHubConnection,
                            onPullGithub = viewModel::pullFromGitHub,
                            onPushGithub = viewModel::requestPushToGitHubWithApkPrompt,
                            onTriggerWebhook = viewModel::saveAndTriggerWebhook,
                            onSaveBoilerplateTemplate = viewModel::saveBoilerplateTemplate,
                            onCaptureActiveProjectAsTemplate = viewModel::saveActiveProjectAsBoilerplateTemplate,
                            onDeleteBoilerplateTemplate = viewModel::deleteBoilerplateTemplate,
                            onLaunchProjectFromTemplate = { name, desc, tmplId ->
                                viewModel.createProjectFromBoilerplateTemplate(name, desc, tmplId)
                                currentDestination = IdeDestination.OPERATOR
                            },
                            savedDesign = savedDesign,
                            isAutoSavingDesign = isAutoSavingDesign,
                            onUpdateAutoSaveOnChange = viewModel::updateAutoSaveOnChange,
                            onPreviewDesign = viewModel::previewDesignCustomization,
                            onSaveDesign = viewModel::saveDesignCustomization,
                            onDiscardDesign = viewModel::discardDesignDraft,
                            onSaveCustomPreset = viewModel::saveCustomColorPreset,
                            onApplyCustomPreset = viewModel::applyCustomColorPreset,
                            onClearCustomPreset = viewModel::clearCustomColorPreset,
                            onSetAirGap = { enabled ->
                                if (!enabled) {
                                    runWithSensitiveBiometricGate(
                                        actionLabel = "DISABLE_AIR_GAP",
                                        subtitle = "Disable Master Air-Gap Egress Lock"
                                    ) {
                                        viewModel.setAirGapEnforced(false)
                                    }
                                } else {
                                    viewModel.setAirGapEnforced(true)
                                }
                            },
                            onSetAllowLanLlm = viewModel::setAllowLanLlm,
                            onSaveLlmConfig = viewModel::saveLlmConfig,
                            onDiscoverModels = viewModel::discoverLocalModels,
                            onUpdateEditorPrefs = viewModel::updateEditorPreferences,
                            onRestoreSnapshot = viewModel::restoreSnapshot,
                            onImportFile = { importFileLauncher.launch(arrayOf("*/*")) },
                            onExportZip = {
                                val slug = activeProjectName.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                                exportZipLauncher.launch("${slug}_handoff.zip")
                            },
                            onClearAuditLogs = viewModel::clearAuditLogs,
                            onVerifyCryptoLedger = viewModel::verifyCryptoLedgerIntegrity,
                            onArchiveLedgerOnly = {
                                viewModel.prepareLedgerArchiveAction(mode = "ARCHIVE_ONLY")
                                ledgerArchiveZipLauncher.launch("aegis_crypto_ledger_archive_${System.currentTimeMillis()}.zip")
                            },
                            onArchiveAndPruneLedger = { keepLatest ->
                                viewModel.prepareLedgerArchiveAction(mode = "ARCHIVE_AND_PRUNE", keepLatestCount = keepLatest)
                                ledgerArchiveZipLauncher.launch("aegis_crypto_ledger_pruned_${System.currentTimeMillis()}.zip")
                            },
                            onArchiveAndWipeLedger = { clearSec, clearTraces ->
                                runWithSensitiveBiometricGate(
                                    actionLabel = "ARCHIVE_AND_WIPE_LEDGER",
                                    subtitle = "Archive & Secure Wipe Audit Ledger"
                                ) {
                                    viewModel.prepareLedgerArchiveAction(
                                        mode = "ARCHIVE_AND_WIPE",
                                        clearSecurityLogs = clearSec,
                                        clearAiTraces = clearTraces
                                    )
                                    ledgerArchiveZipLauncher.launch("aegis_crypto_ledger_prewipe_${System.currentTimeMillis()}.zip")
                                }
                            },
                            onDirectWipeLedger = { clearSec, clearTraces ->
                                runWithSensitiveBiometricGate(
                                    actionLabel = "DIRECT_WIPE_LEDGER",
                                    subtitle = "Secure Wipe Cryptographic Audit Ledger"
                                ) {
                                    viewModel.secureWipeCryptoLedgerDirect(clearSec, clearTraces)
                                }
                            },
                            onSetupVaultPassphrase = { opName, pass, lockEnabled ->
                                runWithSensitiveBiometricGate(
                                    actionLabel = "UPDATE_VAULT_PASSPHRASE",
                                    subtitle = "Seal Vault Passphrase"
                                ) {
                                    viewModel.setupOrUpdateVaultPassphrase(opName, pass, lockEnabled)
                                }
                            },
                            onUpdateVaultLockPolicy = { lockEnabled, autoLock, devCred ->
                                runWithSensitiveBiometricGate(
                                    actionLabel = "UPDATE_VAULT_POLICY",
                                    subtitle = "Change Vault Security Policy"
                                ) {
                                    viewModel.updateVaultLockPolicy(lockEnabled, autoLock, devCred)
                                }
                            },
                            onLockVaultNow = viewModel::lockVaultNow,
                            biometricReport = biometricReport,
                            hasApkWorkflowInActiveProject = files.any { it.relativePath == AutonomousDevOpsEngine.APK_WORKFLOW_PATH },
                            onUpdateBiometricGatePolicy = { gateEntry, gateSensitive ->
                                val disablingGate = (settings.biometricGateAppEntry && !gateEntry) ||
                                    (settings.biometricGateSensitiveSettings && !gateSensitive)
                                if (disablingGate) {
                                    runWithSensitiveBiometricGate(
                                        actionLabel = "UPDATE_BIOMETRIC_POLICY",
                                        subtitle = "Modify Biometric Protection Policy"
                                    ) {
                                        viewModel.updateBiometricGatePolicy(gateEntry, gateSensitive)
                                    }
                                } else {
                                    viewModel.updateBiometricGatePolicy(gateEntry, gateSensitive)
                                }
                            },
                            onTestBiometricPrompt = {
                                val act = fragmentActivity
                                if (act != null) {
                                    SovereignBiometricManager.authenticate(
                                        activity = act,
                                        title = "BiometricPrompt Self-Check",
                                        subtitle = "Samsung Hardware Biometric Verification",
                                        description = "Confirm your fingerprint, face, or device PIN to verify Zero-Trust biometric readiness.",
                                        onSuccess = {
                                            viewModel.recordBiometricAudit("SELF_TEST", "ALLOW", "BiometricPrompt hardware verification succeeded")
                                            viewModel.showMessage("BiometricPrompt verified successfully — Zero-Trust gate is armed")
                                        },
                                        onError = { err ->
                                            viewModel.recordBiometricAudit("SELF_TEST", "DENY", err)
                                            viewModel.showMessage("Biometric verification error: $err")
                                        },
                                        onCancelled = {
                                            viewModel.showMessage("Biometric self-check cancelled")
                                        }
                                    )
                                }
                            },
                            onPromptApkWorkflow = viewModel::promptApkWorkflowManuallyForActiveProject,
                            onRemoveApkWorkflow = viewModel::removeApkWorkflowFromActiveProject,
                            onFactoryResetToProduction = {
                                runWithSensitiveBiometricGate(
                                    actionLabel = "FACTORY_RESET_PRODUCTION",
                                    subtitle = "Reset Workspace to Clean Production Slate"
                                ) {
                                    viewModel.factoryResetToCleanProductionSlate()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    pendingApkWorkflowPrompt?.let { prompt ->
        GitHubApkWorkflowPromptDialog(
            prompt = prompt,
            onAddWorkflow = { viewModel.resolveApkWorkflowPrompt("ADD") },
            onDeclineForProject = { viewModel.resolveApkWorkflowPrompt("DECLINE") },
            onSkipThisTime = { viewModel.resolveApkWorkflowPrompt("SKIP") }
        )
    }
}

private fun launchProtonMailBackupShare(context: Context, recipient: String, archiveUri: Uri) {
    val cleanRecipient = recipient.trim().ifBlank { "iconickass@proton.me" }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_EMAIL, arrayOf(cleanRecipient))
        putExtra(Intent.EXTRA_SUBJECT, "Aegis Sovereign IDE — Compressed Audit Ledger, AI Traces & File Backup (.zip)")
        putExtra(
            Intent.EXTRA_TEXT,
            "Attached is the compressed sovereign backup archive containing your SHA-256 cryptographic audit ledger, full AI thinking traces, and recent project file changes."
        )
        putExtra(Intent.EXTRA_STREAM, archiveUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(sendIntent, "Send Compressed ZIP Backup to $cleanRecipient"))
    }
}
