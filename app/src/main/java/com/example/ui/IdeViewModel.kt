package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AgentCommandLogEntity
import com.example.data.local.AgentStatusLogEntity
import com.example.data.local.AiOpsPolicyEntity
import com.example.data.local.AiTraceEventEntity
import com.example.data.local.AutonomousOpsRunEntity
import com.example.data.local.BackupExportRecordEntity
import com.example.data.local.ConnectedPlatformEntity
import com.example.data.local.CryptoAuditLedgerEntity
import com.example.data.local.EnterpriseAccountEntity
import com.example.data.local.FileSandboxManager
import com.example.data.local.GitHubAccountEntity
import com.example.data.local.LocalRuntimeAssetEntity
import com.example.data.local.OmaMemoryEntity
import com.example.data.local.OmaNotificationEntity
import com.example.data.local.SecurityAuditEntity
import com.example.data.local.SovereignIdeDatabase
import com.example.data.local.WorkforceAgentEntity
import com.example.data.local.WorkspaceFileEntity
import com.example.data.local.WorkspaceProjectEntity
import com.example.data.local.WorkspaceSnapshotEntity
import com.example.data.local.WorkspaceTaskEntity
import com.example.data.preferences.DebouncedSettingsWriter
import com.example.data.preferences.LlmProviderType
import com.example.data.preferences.ReasoningEffortLevel
import com.example.data.preferences.SovereignPreferencesRepository
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.BoilerplateFileSpec
import com.example.data.repository.LedgerStorageMetrics
import com.example.data.repository.LedgerVerificationReport
import com.example.data.repository.ParsedBoilerplateTemplate
import com.example.data.repository.PlatformSaveReport
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.ai.AgentPatch
import com.example.engine.ai.AutonomousAgentEngine
import com.example.engine.ai.DetectedGgufModel
import com.example.engine.ai.GgufFileSystemScanner
import com.example.engine.ai.GgufScanResult
import com.example.engine.ai.LocalLlmClient
import com.example.engine.ai.LocalLlmModelBridge
import com.example.engine.ai.LocalRuntimeAssetManager
import com.example.engine.ai.ModelDiscoveryResult
import com.example.engine.ai.ModelSwitchEvent
import com.example.engine.ai.OmaInternalControlBridge
import com.example.engine.ai.OperationsManagerEngine
import com.example.engine.ai.ParsedOmaMessage
import com.example.engine.ai.ParsedOperatorMessage
import com.example.engine.ai.UploadedAttachment
import com.example.engine.ide.CodeDiagnostic
import com.example.engine.ide.CodeDiagnosticsEngine
import com.example.engine.ide.SovereignTerminalEngine
import com.example.engine.ide.TerminalEntry
import com.example.engine.integrations.AutonomousDevOpsEngine
import com.example.engine.integrations.ConnectedPlatformClient
import com.example.engine.integrations.GitHubBranchInfo
import com.example.engine.integrations.GitHubIntegrationClient
import com.example.engine.integrations.GitHubIssueInfo
import com.example.engine.integrations.GitHubPullRequestInfo
import com.example.engine.integrations.GitHubRepoSummary
import com.example.engine.integrations.GitHubResult
import com.example.engine.integrations.GitHubWorkflowRunInfo
import com.example.engine.integrations.OpsPipelinePlaybook
import com.example.engine.integrations.ParsedOpsRun
import com.example.engine.integrations.PlatformDispatchResult
import com.example.engine.security.SovereignBiometricManager
import com.example.engine.security.SovereignCryptoVault
import com.example.engine.security.ZeroTrustGuard
import com.example.engine.telemetry.AgentNetworkEgressMonitor
import com.example.engine.telemetry.NetworkEgressSnapshot
import com.example.engine.telemetry.SovereignNotificationManager
import com.example.engine.telemetry.SystemResourceMonitor
import com.example.engine.telemetry.SystemResourceSnapshot
import com.example.engine.telemetry.TraceBackupExportManager
import com.example.engine.web.EmbeddedWebIdeServer
import com.example.engine.web.WebServerState
import com.example.ui.theme.CustomColorPresetSlot
import com.example.ui.theme.DesignCustomization
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class IdeDestination(val route: String, val label: String) {
    OMA("oma", "OMa"),
    OPERATOR("operator", "Operator"),
    WORKSPACE("workspace", "IDE"),
    AI_OPS("ai_ops", "Ops"),
    WEB_BRIDGE("web_bridge", "Web App"),
    ENTERPRISE("enterprise", "Studio")
}

enum class BottomPaneTab { TERMINAL, DIAGNOSTICS, PREVIEW }

data class EditorBufferState(
    val activeFilePath: String? = null,
    val content: String = "",
    val language: String = "plaintext",
    val isDirty: Boolean = false,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList()
)

data class PendingApkWorkflowPrompt(
    val projectId: Long,
    val projectName: String,
    val targetRepo: String = "",
    val branch: String = "main",
    val commitMessage: String = "",
    val isPushFlow: Boolean = false
)

class IdeViewModel(application: Application) : AndroidViewModel(application) {

    private val db = SovereignIdeDatabase.getInstance(application)
    private val sandbox = FileSandboxManager(application)
    private val repository = SovereignIdeRepository(db, sandbox)
    private val prefsRepo = SovereignPreferencesRepository(application)
    private val llmClient = LocalLlmClient(repository)
    private val ggufScanner = GgufFileSystemScanner(application)
    private val modelBridge = LocalLlmModelBridge(ggufScanner, repository, prefsRepo)
    private val agentEngine = AutonomousAgentEngine(repository, llmClient, modelBridge)
    private val terminalEngine = SovereignTerminalEngine(repository)
    private val githubClient = GitHubIntegrationClient(repository)
    private val platformClient = ConnectedPlatformClient(repository, githubClient)
    private val devOpsEngine = AutonomousDevOpsEngine(repository, githubClient, platformClient)
    private val runtimeAssetManager = LocalRuntimeAssetManager(application, repository)
    private val traceBackupManager = TraceBackupExportManager(application, repository)
    private val notificationManager = SovereignNotificationManager(application, repository)
    private val systemResourceMonitor = SystemResourceMonitor(application)
    private val omaEngine = OperationsManagerEngine(repository, notificationManager)

    private val persistedSettings: StateFlow<SovereignSettings> = prefsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SovereignSettings()
    )

    private val _liveDesignDraft = MutableStateFlow<DesignCustomization?>(null)

    val settings: StateFlow<SovereignSettings> = combine(persistedSettings, _liveDesignDraft) { persisted, draft ->
        if (draft != null) persisted.copy(design = draft) else persisted
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SovereignSettings()
    )

    val savedDesign: StateFlow<DesignCustomization> = persistedSettings
        .map { it.design }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = DesignCustomization()
        )

    val hasUnsavedDesignChanges: StateFlow<Boolean> = combine(persistedSettings, _liveDesignDraft) { persisted, draft ->
        draft != null && draft != persisted.design
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = false
    )

    private val designAutoSaveWriter = DebouncedSettingsWriter<DesignCustomization>(
        scope = viewModelScope,
        onFlush = { draft -> persistDesignCustomizationInternal(draft, isAutoSave = true) }
    )

    private data class EditorPrefsDraft(val fontSizeSp: Int, val wordWrap: Boolean, val autoApply: Boolean)

    private val editorPrefsAutoSaveWriter = DebouncedSettingsWriter<EditorPrefsDraft>(
        scope = viewModelScope,
        onFlush = { draft -> prefsRepo.updateEditorPrefs(draft.fontSizeSp, draft.wordWrap, draft.autoApply) }
    )

    val isAutoSavingDesign: StateFlow<Boolean> = designAutoSaveWriter.isPending

    private val webServer = EmbeddedWebIdeServer(
        repository = repository,
        agentEngine = agentEngine,
        terminalEngine = terminalEngine,
        githubClient = githubClient,
        devOpsEngine = devOpsEngine,
        traceBackupManager = traceBackupManager,
        settingsProvider = { settings.value }
    )
    val webServerState: StateFlow<WebServerState> = webServer.state

    val accounts: StateFlow<List<EnterpriseAccountEntity>> = repository.observeAccounts().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _selectedAccountId = MutableStateFlow(1L)
    val selectedAccountId: StateFlow<Long> = _selectedAccountId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val workforce: StateFlow<List<WorkforceAgentEntity>> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeWorkforce(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val projects: StateFlow<List<WorkspaceProjectEntity>> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeProjectsForAccount(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedProjectId = MutableStateFlow<Long?>(null)
    val selectedProjectId: StateFlow<Long?> = _selectedProjectId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val projectFiles: StateFlow<List<WorkspaceFileEntity>> = _selectedProjectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeFiles(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val operatorMessages: StateFlow<List<ParsedOperatorMessage>> = _selectedProjectId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList())
            else repository.observeOperatorChat(id).map { list -> list.map(AutonomousAgentEngine::parseOperatorMessage) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val snapshots: StateFlow<List<WorkspaceSnapshotEntity>> = _selectedProjectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeSnapshots(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<SecurityAuditEntity>> = repository.observeAuditLogs().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val cryptoLedger: StateFlow<List<CryptoAuditLedgerEntity>> = repository.observeCryptoLedger().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _ledgerVerification = MutableStateFlow<LedgerVerificationReport?>(null)
    val ledgerVerification: StateFlow<LedgerVerificationReport?> = _ledgerVerification.asStateFlow()

    private val _ledgerStorageMetrics = MutableStateFlow(
        LedgerStorageMetrics(
            totalEntries = 0,
            estimatedBytes = 0L,
            softLimitEntries = 500,
            softLimitBytes = 1_048_576L,
            usageRatio = 0f,
            isNearLimit = false,
            isOverLimit = false,
            oldestTimestampMs = null,
            newestTimestampMs = null
        )
    )
    val ledgerStorageMetrics: StateFlow<LedgerStorageMetrics> = _ledgerStorageMetrics.asStateFlow()

    private data class PendingLedgerArchiveAction(
        val mode: String, // ARCHIVE_ONLY, ARCHIVE_AND_PRUNE, ARCHIVE_AND_WIPE
        val keepLatestCount: Int = 50,
        val clearSecurityLogs: Boolean = false,
        val clearAiTraces: Boolean = false
    )

    private var pendingLedgerArchiveAction: PendingLedgerArchiveAction? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val boilerplateTemplates: StateFlow<List<ParsedBoilerplateTemplate>> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeBoilerplateTemplates(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val projectTasks: StateFlow<List<WorkspaceTaskEntity>> = _selectedProjectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeTasksForProject(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val accountTasks: StateFlow<List<WorkspaceTaskEntity>> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeTasksForAccount(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val accountOpsRuns: StateFlow<List<AutonomousOpsRunEntity>> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeOpsRunsForAccount(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isVaultUnlocked = MutableStateFlow(true)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _vaultAuthError = MutableStateFlow<String?>(null)
    val vaultAuthError: StateFlow<String?> = _vaultAuthError.asStateFlow()

    private val _vaultLockoutUntilMs = MutableStateFlow(0L)
    val vaultLockoutUntilMs: StateFlow<Long> = _vaultLockoutUntilMs.asStateFlow()

    private var vaultFailedAttempts = 0

    private val _pendingAttachments = MutableStateFlow<List<UploadedAttachment>>(emptyList())
    val pendingAttachments: StateFlow<List<UploadedAttachment>> = _pendingAttachments.asStateFlow()

    private val _editorBuffer = MutableStateFlow(EditorBufferState())
    val editorBuffer: StateFlow<EditorBufferState> = _editorBuffer.asStateFlow()

    private val _diagnostics = MutableStateFlow<List<CodeDiagnostic>>(emptyList())
    val diagnostics: StateFlow<List<CodeDiagnostic>> = _diagnostics.asStateFlow()

    private val _terminalLogs = MutableStateFlow(
        listOf(
            TerminalEntry(
                command = "boot",
                output = "Aegis Enterprise Sandbox Shell ready. Zero-Trust Air-Gap active.\nType 'help' for workspace commands."
            )
        )
    )
    val terminalLogs: StateFlow<List<TerminalEntry>> = _terminalLogs.asStateFlow()

    private val _previewHtml = MutableStateFlow("")
    val previewHtml: StateFlow<String> = _previewHtml.asStateFlow()

    private val _previewConsole = MutableStateFlow<List<String>>(emptyList())
    val previewConsole: StateFlow<List<String>> = _previewConsole.asStateFlow()

    private val _isOperatorBusy = MutableStateFlow(false)
    val isOperatorBusy: StateFlow<Boolean> = _isOperatorBusy.asStateFlow()

    private val _discoveredModels = MutableStateFlow<List<String>>(emptyList())
    val discoveredModels: StateFlow<List<String>> = _discoveredModels.asStateFlow()

    private val _discoveryStatus = MutableStateFlow<String?>(null)
    val discoveryStatus: StateFlow<String?> = _discoveryStatus.asStateFlow()

    private val _githubRepos = MutableStateFlow<List<GitHubRepoSummary>>(emptyList())
    val githubRepos: StateFlow<List<GitHubRepoSummary>> = _githubRepos.asStateFlow()

    private val _githubStatus = MutableStateFlow<String?>(null)
    val githubStatus: StateFlow<String?> = _githubStatus.asStateFlow()

    private val _isGithubBusy = MutableStateFlow(false)
    val isGithubBusy: StateFlow<Boolean> = _isGithubBusy.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val aiOpsPolicy: StateFlow<AiOpsPolicyEntity?> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeAiOpsPolicy(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val githubAccounts: StateFlow<List<GitHubAccountEntity>> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeGitHubAccounts(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val connectedPlatforms: StateFlow<List<ConnectedPlatformEntity>> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeConnectedPlatforms(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val opsRuns: StateFlow<List<ParsedOpsRun>> = _selectedProjectId
        .flatMapLatest { pid ->
            if (pid == null) flowOf(emptyList())
            else repository.observeOpsRunsForProject(pid).map { list -> list.map(AutonomousDevOpsEngine::parseRun) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _githubBranches = MutableStateFlow<List<GitHubBranchInfo>>(emptyList())
    val githubBranches: StateFlow<List<GitHubBranchInfo>> = _githubBranches.asStateFlow()

    private val _githubPullRequests = MutableStateFlow<List<GitHubPullRequestInfo>>(emptyList())
    val githubPullRequests: StateFlow<List<GitHubPullRequestInfo>> = _githubPullRequests.asStateFlow()

    private val _githubWorkflowRuns = MutableStateFlow<List<GitHubWorkflowRunInfo>>(emptyList())
    val githubWorkflowRuns: StateFlow<List<GitHubWorkflowRunInfo>> = _githubWorkflowRuns.asStateFlow()

    private val _githubIssues = MutableStateFlow<List<GitHubIssueInfo>>(emptyList())
    val githubIssues: StateFlow<List<GitHubIssueInfo>> = _githubIssues.asStateFlow()

    private val _isOpsBusy = MutableStateFlow(false)
    val isOpsBusy: StateFlow<Boolean> = _isOpsBusy.asStateFlow()

    private val _opsLiveStatus = MutableStateFlow<String?>(null)
    val opsLiveStatus: StateFlow<String?> = _opsLiveStatus.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val runtimeAssets: StateFlow<List<LocalRuntimeAssetEntity>> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeRuntimeAssets(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val aiTraces: StateFlow<List<AiTraceEventEntity>> = repository.observeAllAiTraces().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val backupExports: StateFlow<List<BackupExportRecordEntity>> = repository.observeBackupExports().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _isRuntimeBusy = MutableStateFlow(false)
    val isRuntimeBusy: StateFlow<Boolean> = _isRuntimeBusy.asStateFlow()

    val ggufScanResult: StateFlow<GgufScanResult?> = modelBridge.scanResult
    val detectedGgufModels: StateFlow<List<DetectedGgufModel>> = modelBridge.detectedModels
    val activeBridgeModel: StateFlow<DetectedGgufModel?> = modelBridge.activeModel
    val modelSwitchHistory: StateFlow<List<ModelSwitchEvent>> = modelBridge.switchHistory

    private val _isScanningGgufFolder = MutableStateFlow(false)
    val isScanningGgufFolder: StateFlow<Boolean> = _isScanningGgufFolder.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val _latestBackupShareUri = MutableStateFlow<Uri?>(null)
    val latestBackupShareUri: StateFlow<Uri?> = _latestBackupShareUri.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val omaMemories: StateFlow<List<OmaMemoryEntity>> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeOmaMemories(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val omaMessages: StateFlow<List<ParsedOmaMessage>> = _selectedAccountId
        .flatMapLatest { accId ->
            repository.observeOmaChat(accId).map { list -> list.map(OperationsManagerEngine::parseMessage) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<OmaNotificationEntity>> = repository.observeNotifications().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val unreadNotificationCount: StateFlow<Int> = repository.observeUnreadNotificationCount().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    private val _isOmaBusy = MutableStateFlow(false)
    val isOmaBusy: StateFlow<Boolean> = _isOmaBusy.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(notificationManager.hasSystemNotificationPermission())
    val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

    private val _omaPendingNavigation = MutableStateFlow<IdeDestination?>(null)
    val omaPendingNavigation: StateFlow<IdeDestination?> = _omaPendingNavigation.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val agentCommandLogs: StateFlow<List<AgentCommandLogEntity>> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeAgentCommandLogs(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val agentStatusLogs: StateFlow<List<AgentStatusLogEntity>> = _selectedAccountId
        .flatMapLatest { accId -> repository.observeAgentStatusLogs(accId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isPlatformSaving = MutableStateFlow(false)
    val isPlatformSaving: StateFlow<Boolean> = _isPlatformSaving.asStateFlow()

    private val _lastPlatformSaveReport = MutableStateFlow<PlatformSaveReport?>(null)
    val lastPlatformSaveReport: StateFlow<PlatformSaveReport?> = _lastPlatformSaveReport.asStateFlow()

    private val _isResourceMonitorPaused = MutableStateFlow(false)
    val isResourceMonitorPaused: StateFlow<Boolean> = _isResourceMonitorPaused.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val systemResources: StateFlow<SystemResourceSnapshot> = _isResourceMonitorPaused
        .flatMapLatest { paused ->
            if (paused) {
                flowOf(systemResourceMonitor.sampleNow(activeAgentsCount = countActiveAutonomousWorkers()))
            } else {
                systemResourceMonitor.observe(
                    intervalMs = 2000L,
                    activeAgentsProvider = { countActiveAutonomousWorkers() }
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(3000),
            initialValue = SystemResourceSnapshot()
        )

    val networkEgressSnapshot: StateFlow<NetworkEgressSnapshot> = kotlinx.coroutines.flow.merge(
        AgentNetworkEgressMonitor.snapshot,
        kotlinx.coroutines.flow.flow {
            while (true) {
                emit(AgentNetworkEgressMonitor.pollOsTrafficStats())
                kotlinx.coroutines.delay(2500L)
            }
        }
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(3000),
        initialValue = AgentNetworkEgressMonitor.snapshot.value
    )

    private val _pendingApkWorkflowPrompt = MutableStateFlow<PendingApkWorkflowPrompt?>(null)
    val pendingApkWorkflowPrompt: StateFlow<PendingApkWorkflowPrompt?> = _pendingApkWorkflowPrompt.asStateFlow()

    private val _isAutoSetupRunning = MutableStateFlow(false)
    val isAutoSetupRunning: StateFlow<Boolean> = _isAutoSetupRunning.asStateFlow()

    init {
        viewModelScope.launch {
            val defaultAccountId = repository.ensureEnterpriseSeedData()
            val allAccounts = repository.getAccountsOnce()
            val savedSettings = prefsRepo.getSettingsOnce()
            val canBiometric = SovereignBiometricManager.checkAvailability(getApplication()).state.canAuthenticate
            val needsPassphraseLock = savedSettings.vaultLockEnabled && savedSettings.vaultPassphraseHash.isNotBlank()
            val needsBiometricEntryLock = savedSettings.biometricGateAppEntry && canBiometric
            if (needsPassphraseLock || needsBiometricEntryLock) {
                _isVaultUnlocked.value = false
            }
            val activeAcc = if (allAccounts.any { it.id == savedSettings.activeAccountId }) savedSettings.activeAccountId else defaultAccountId
            selectAccount(activeAcc)
            _ledgerVerification.value = repository.verifyCryptoAuditLedgerIntegrity()

            // Auto-start local loopback Web URL (127.0.0.1) on every launch — 100% Air-Gap safe on-device.
            // External LAN binding (0.0.0.0) is only enabled when Air-Gap is explicitly turned OFF.
            if (!webServerState.value.isRunning) {
                val safeBindLan = !savedSettings.airGapEnforced && savedSettings.webServerBindLan
                webServer.start(savedSettings.webServerPort, safeBindLan)
            }

            // Ensure 6-hour periodic WorkManager compressed ZIP & transcript backup is active
            TraceBackupExportManager.schedulePeriodicBackup(
                context = getApplication(),
                enabled = savedSettings.autoBackupEnabled,
                intervalHours = savedSettings.backupIntervalHours
            )

            // Scan bound local .gguf folder + app-private vault on startup for the model-switching bridge
            modelBridge.scanAndSyncFolder(
                accountId = activeAcc,
                treeUriString = savedSettings.ggufFolderUri,
                folderLabel = savedSettings.ggufFolderLabel,
                currentSettings = savedSettings
            )

            if (!savedSettings.firstLaunchAutoSetupComplete) {
                runAutonomousAiSelfSetupInternal(accountId = activeAcc, isManualTrigger = false)
            }
        }

        // Keep Zero-Trust Agent Network Egress Monitor synced with Air-Gap state & autonomous workforce
        viewModelScope.launch {
            settings.collect { currentSettings ->
                AgentNetworkEgressMonitor.updateAirGapState(currentSettings.airGapEnforced)
            }
        }
        viewModelScope.launch {
            workforce.collect { agents ->
                AgentNetworkEgressMonitor.syncWorkforceAgents(agents)
            }
        }
        viewModelScope.launch {
            AgentNetworkEgressMonitor.unexpectedAlerts.collect { alertEvent ->
                val accId = _selectedAccountId.value
                repository.logAudit(
                    category = "EGRESS_ANOMALY",
                    actor = alertEvent.agentName,
                    target = alertEvent.host,
                    verdict = if (alertEvent.blocked) "DENY" else "ALERT",
                    details = alertEvent.reason
                )
                repository.appendCryptoAudit(
                    eventType = "EGRESS_ANOMALY",
                    actor = alertEvent.agentName,
                    target = alertEvent.endpointPreview,
                    verdict = if (alertEvent.blocked) "DENY" else "ALERT",
                    payloadSummary = "${alertEvent.reason} (${AgentNetworkEgressMonitor.formatBytes(alertEvent.outgoingBytes)})",
                    accountId = accId
                )
                notificationManager.notifyCriticalError(
                    accountId = accId,
                    agentName = alertEvent.agentName,
                    errorTitle = "Unexpected Egress Detected",
                    errorDetails = alertEvent.reason,
                    actionTarget = "OMA",
                    settings = settings.value
                )
            }
        }

        viewModelScope.launch {
            projectFiles.collect { files ->
                val currentPath = _editorBuffer.value.activeFilePath
                if (files.isEmpty()) {
                    _editorBuffer.value = EditorBufferState()
                    _diagnostics.value = emptyList()
                    return@collect
                }
                val match = files.find { it.relativePath == currentPath }
                if (match == null) {
                    openFileInternal(files.first())
                } else if (!_editorBuffer.value.isDirty && match.content != _editorBuffer.value.content) {
                    openFileInternal(match)
                }
                refreshDiagnostics(files)
                rebuildPreviewBundle(files)
            }
        }

        viewModelScope.launch {
            repository.observeCryptoLedgerCount().collect {
                _ledgerStorageMetrics.value = repository.getCryptoLedgerStorageMetrics()
            }
        }
    }

    fun consumeSnackbar() { _snackbarMessage.value = null }
    fun showMessage(msg: String) { _snackbarMessage.value = msg }

    // --- Enterprise Accounts & Workforce ---
    fun selectAccount(accountId: Long) {
        _selectedAccountId.value = accountId
        viewModelScope.launch {
            prefsRepo.updateActiveAccount(accountId)
            val accProjects = repository.getProjectsForAccountOnce(accountId)
            if (accProjects.isNotEmpty()) {
                selectProject(accProjects.first().id)
            } else {
                _selectedProjectId.value = null
                _editorBuffer.value = EditorBufferState()
            }
        }
    }

    fun createAccount(orgName: String, handle: String, tier: String) {
        viewModelScope.launch {
            val id = repository.createAccount(orgName, handle, tier)
            selectAccount(id)
            showMessage("Provisioned isolated account '$orgName'")
        }
    }

    fun deleteAccount(accountId: Long) {
        viewModelScope.launch {
            val all = repository.getAccountsOnce()
            if (all.size <= 1) {
                showMessage("Cannot delete the last sovereign account")
                return@launch
            }
            repository.deleteAccount(accountId)
            val remaining = repository.getAccountsOnce()
            remaining.firstOrNull()?.let { selectAccount(it.id) }
            showMessage("Account purged from local vault")
        }
    }

    fun addWorkforceAgent(name: String, role: String, directive: String, autonomy: String, accentHex: String) {
        viewModelScope.launch {
            repository.upsertWorkforceAgent(
                WorkforceAgentEntity(
                    accountId = _selectedAccountId.value,
                    name = name.trim(),
                    role = role,
                    directive = directive.trim(),
                    autonomyLevel = autonomy,
                    accentHex = accentHex,
                    enabled = true
                )
            )
            repository.recordAgentStatusTransition(
                accountId = _selectedAccountId.value,
                agentName = name.trim(),
                agentRole = role,
                newStatus = "ONLINE",
                activeTask = "Workforce Roster",
                detail = "Specialist agent provisioned ($autonomy)"
            )
            showMessage("Added specialist agent '$name'")
        }
    }

    fun toggleWorkforceAgent(agent: WorkforceAgentEntity) {
        viewModelScope.launch {
            val nextEnabled = !agent.enabled
            repository.upsertWorkforceAgent(agent.copy(enabled = nextEnabled))
            repository.recordAgentStatusTransition(
                accountId = _selectedAccountId.value,
                agentName = agent.name,
                agentRole = agent.role,
                newStatus = if (nextEnabled) "ONLINE" else "PAUSED",
                activeTask = "Roster Toggle",
                detail = if (nextEnabled) "Agent activated for autonomous delegation" else "Agent paused by user"
            )
        }
    }

    fun updateWorkforceAgent(agent: WorkforceAgentEntity) {
        viewModelScope.launch {
            repository.upsertWorkforceAgent(agent)
            showMessage("Updated system prompt for '${agent.name}'")
        }
    }

    fun deleteWorkforceAgent(agent: WorkforceAgentEntity) {
        if (agent.role == "PRIMARY_OPERATOR") return
        viewModelScope.launch {
            repository.deleteWorkforceAgent(agent.id)
            repository.recordAgentStatusTransition(
                accountId = _selectedAccountId.value,
                agentName = agent.name,
                agentRole = agent.role,
                newStatus = "OFFLINE",
                activeTask = "Roster Removal",
                detail = "Specialist agent removed from workforce"
            )
            showMessage("Removed agent '${agent.name}'")
        }
    }

    // --- Primary Operator Chat & Multi-File Upload ---
    fun attachUploadedFiles(uris: List<Uri>) {
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                val resolver = getApplication<Application>().contentResolver
                uris.mapNotNull { uri ->
                    runCatching {
                        var displayName = "upload_${System.currentTimeMillis()}.txt"
                        var size = 0L
                        resolver.query(uri, null, null, null, null)?.use { c ->
                            val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                            if (c.moveToFirst()) {
                                if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: displayName
                                if (sizeIdx >= 0) size = c.getLong(sizeIdx)
                            }
                        }
                        val cleanName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                        val mime = resolver.getType(uri) ?: "text/plain"
                        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                        val actualSize = if (size > 0) size else bytes.size.toLong()
                        val textSnippet = if (mime.startsWith("text/") || mime.contains("json") || mime.contains("xml") || mime.contains("javascript") || cleanName.substringAfterLast('.', "").lowercase() in setOf("kt", "java", "py", "ts", "tsx", "js", "html", "css", "md", "yaml", "yml", "sql", "rs", "go", "cpp", "txt", "csv")) {
                            String(bytes.take(48_000).toByteArray(), Charsets.UTF_8)
                        } else {
                            "[Binary attachment: $cleanName ($mime, $actualSize bytes)]"
                        }
                        UploadedAttachment(
                            fileName = cleanName,
                            mimeType = mime,
                            sizeBytes = actualSize,
                            textSnippet = textSnippet,
                            workspacePath = "uploads/$cleanName"
                        )
                    }.getOrNull()
                }
            }
            if (added.isNotEmpty()) {
                _pendingAttachments.update { it + added }
                showMessage("Attached ${added.size} file(s) for Primary Operator")
            }
        }
    }

    fun removePendingAttachment(fileName: String) {
        _pendingAttachments.update { list -> list.filterNot { it.fileName == fileName } }
    }

    fun sendOperatorCommand(prompt: String) {
        val projectId = _selectedProjectId.value ?: return
        if (prompt.isBlank() || _isOperatorBusy.value) return
        val attachments = _pendingAttachments.value
        _pendingAttachments.value = emptyList()
        viewModelScope.launch {
            _isOperatorBusy.value = true
            try {
                if (_editorBuffer.value.isDirty && _editorBuffer.value.activeFilePath != null) {
                    repository.saveFile(projectId, _editorBuffer.value.activeFilePath!!, _editorBuffer.value.content, actor = "IDE_AUTOSAVE")
                    _editorBuffer.update { it.copy(isDirty = false) }
                }
                val currentSettings = settings.value
                val result = agentEngine.executeOperatorCommand(
                    accountId = _selectedAccountId.value,
                    projectId = projectId,
                    prompt = prompt,
                    attachments = attachments,
                    activeFilePath = _editorBuffer.value.activeFilePath,
                    workforce = workforce.value,
                    settings = currentSettings
                )
                rebuildPreviewBundle(repository.getFilesOnce(projectId))
                if (result.patches.isNotEmpty()) {
                    if (currentSettings.autoApplyAgentPatches) {
                        notificationManager.notifyMajorTaskCompleted(
                            accountId = _selectedAccountId.value,
                            agentName = "Aegis Primary Operator",
                            taskTitle = "Built ${result.patches.size} workspace file(s)",
                            summary = "Generated and applied ${result.patches.joinToString(", ") { it.relativePath }.take(220)}",
                            actionTarget = "OPERATOR",
                            settings = currentSettings
                        )
                    } else {
                        notificationManager.notifyManualInputRequired(
                            accountId = _selectedAccountId.value,
                            agentName = "Aegis Primary Operator",
                            promptTitle = "Review ${result.patches.size} file patch(es)",
                            reason = "Auto-apply is disabled. Inspect and approve generated patches for: ${result.patches.joinToString(", ") { it.relativePath }.take(200)}",
                            actionTarget = "OPERATOR",
                            settings = currentSettings
                        )
                    }
                    showMessage("Operator built ${result.patches.size} file(s) — Live Preview ready")
                }
            } catch (t: Throwable) {
                val errMsg = t.message ?: "Unexpected Primary Operator execution error"
                repository.recordAgentCommandLog(
                    AgentCommandLogEntity(
                        accountId = _selectedAccountId.value,
                        projectId = projectId,
                        agentName = "Aegis Primary Operator",
                        actionType = "OPERATOR_COMMAND",
                        commandInput = prompt.take(240),
                        target = "Project#$projectId",
                        status = "FAILED",
                        detailSummary = errMsg.take(360),
                        auditPayload = t.stackTraceToString().take(800),
                        durationMs = 1L
                    )
                )
                repository.recordAgentStatusTransition(
                    accountId = _selectedAccountId.value,
                    agentName = "Aegis Primary Operator",
                    agentRole = "PRIMARY_OPERATOR",
                    newStatus = "ERROR",
                    activeTask = prompt.take(80),
                    detail = errMsg.take(240)
                )
                notificationManager.notifyCriticalError(
                    accountId = _selectedAccountId.value,
                    agentName = "Aegis Primary Operator",
                    errorTitle = "Command execution failed",
                    errorDetails = errMsg,
                    actionTarget = "OPERATOR",
                    settings = settings.value
                )
                showMessage("Operator error: $errMsg")
            } finally {
                _isOperatorBusy.value = false
            }
        }
    }

    fun applyOperatorPatches(messageId: Long, patches: List<AgentPatch>) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            agentEngine.applyPatches(projectId, messageId, patches)
            rebuildPreviewBundle(repository.getFilesOnce(projectId))
            showMessage("Applied ${patches.size} Operator file(s)")
        }
    }

    fun revertOperatorPatches(messageId: Long, patches: List<AgentPatch>) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            agentEngine.revertPatches(projectId, messageId, patches)
            rebuildPreviewBundle(repository.getFilesOnce(projectId))
            showMessage("Reverted Operator changes")
        }
    }

    fun generateHandoffBrief() {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val project = repository.getProjectById(projectId) ?: return@launch
            val account = repository.getAccountById(project.accountId)
            val files = repository.getFilesOnce(projectId)
            val diags = files.flatMap { CodeDiagnosticsEngine.analyzeFile(it.relativePath, it.language, it.content) }
            val brief = buildString {
                appendLine("# Desktop & Team Engineering Handoff Brief")
                appendLine()
                appendLine("- **Organization / Account:** ${account?.orgName ?: "Sovereign"} (`${account?.isolationNamespace ?: "local"}`)")
                appendLine("- **Project:** ${project.name}")
                appendLine("- **GitHub Target:** ${project.githubRepo.ifBlank { "Not linked yet (export ZIP or link in Enterprise > GitHub)" }} (${project.githubBranch})")
                appendLine("- **Files Included:** ${files.size}")
                appendLine("- **Static Diagnostics / Security Findings:** ${diags.size}")
                appendLine()
                appendLine("## File Inventory & SHA-256 Checksums")
                files.forEach { f ->
                    appendLine("- `${f.relativePath}` (${f.language}, `${f.sha256.take(16)}`)")
                }
                appendLine()
                appendLine("## Desktop / Laptop Continuation Steps")
                appendLine("1. Export ZIP via **Enterprise > GitHub & Deploy > Export ZIP** OR push directly via **Commit & Push**.")
                appendLine("2. Open the extracted folder in VS Code / Android Studio / JetBrains IDE.")
                appendLine("3. Or keep developing live from any browser on your LAN via the **Web App** tab.")
            }
            val saved = repository.saveFile(projectId, "HANDOFF_BRIEF.md", brief, actor = "HANDOFF_GEN")
            openFileInternal(saved)
            showMessage("Generated HANDOFF_BRIEF.md for desktop continuation")
        }
    }

    // --- Projects, Editor & Preview ---
    fun selectProject(projectId: Long) {
        if (_selectedProjectId.value == projectId) return
        _selectedProjectId.value = projectId
        _editorBuffer.value = EditorBufferState()
        viewModelScope.launch {
            val files = repository.getFilesOnce(projectId)
            files.firstOrNull()?.let { openFileInternal(it) }
            refreshDiagnostics(files)
            rebuildPreviewBundle(files)
        }
    }

    fun openFile(file: WorkspaceFileEntity) = openFileInternal(file)

    private fun openFileInternal(file: WorkspaceFileEntity) {
        _editorBuffer.value = EditorBufferState(
            activeFilePath = file.relativePath,
            content = file.content,
            language = file.language,
            isDirty = false
        )
    }

    fun updateEditorContent(newContent: String) {
        val current = _editorBuffer.value
        if (current.content == newContent) return
        _editorBuffer.value = current.copy(
            content = newContent,
            isDirty = true,
            undoStack = (current.undoStack + current.content).takeLast(30),
            redoStack = emptyList()
        )
        val path = current.activeFilePath ?: return
        val singleDiags = CodeDiagnosticsEngine.analyzeFile(path, current.language, newContent)
        _diagnostics.value = singleDiags + _diagnostics.value.filter { it.filePath != path }
    }

    fun insertEditorSnippet(snippet: String) = updateEditorContent(_editorBuffer.value.content + snippet)

    fun undoEditor() {
        val current = _editorBuffer.value
        val prev = current.undoStack.lastOrNull() ?: return
        _editorBuffer.value = current.copy(
            content = prev,
            isDirty = true,
            undoStack = current.undoStack.dropLast(1),
            redoStack = (current.redoStack + current.content).takeLast(30)
        )
    }

    fun redoEditor() {
        val current = _editorBuffer.value
        val next = current.redoStack.lastOrNull() ?: return
        _editorBuffer.value = current.copy(
            content = next,
            isDirty = true,
            undoStack = (current.undoStack + current.content).takeLast(30),
            redoStack = current.redoStack.dropLast(1)
        )
    }

    fun saveActiveFile() {
        val projectId = _selectedProjectId.value ?: return
        val buf = _editorBuffer.value
        val path = buf.activeFilePath ?: return
        viewModelScope.launch {
            repository.saveFile(projectId, path, buf.content, actor = "IDE_EDITOR")
            _editorBuffer.update { it.copy(isDirty = false) }
            rebuildPreviewBundle(repository.getFilesOnce(projectId))
            showMessage("Saved $path locally")
        }
    }

    fun formatActiveFile() {
        val buf = _editorBuffer.value
        if (buf.activeFilePath == null) return
        updateEditorContent(CodeDiagnosticsEngine.formatCode(buf.language, buf.content))
        saveActiveFile()
    }

    fun createNewFile(rawPath: String) {
        val projectId = _selectedProjectId.value ?: return
        val clean = ZeroTrustGuard.sanitizeRelativePath(rawPath) ?: run {
            showMessage("Invalid path. Avoid leading slashes or '..'")
            return
        }
        viewModelScope.launch {
            val saved = repository.saveFile(projectId, clean, "", actor = "IDE_USER")
            openFileInternal(saved)
            showMessage("Created $clean")
        }
    }

    fun deleteFile(relativePath: String) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            repository.deleteFile(projectId, relativePath, actor = "IDE_USER")
            if (_editorBuffer.value.activeFilePath == relativePath) {
                val remaining = repository.getFilesOnce(projectId)
                remaining.firstOrNull()?.let { openFileInternal(it) } ?: run { _editorBuffer.value = EditorBufferState() }
            }
            showMessage("Deleted $relativePath")
        }
    }

    fun createProject(name: String, description: String, templateType: String) {
        createProject(
            name = name,
            description = description,
            templateType = templateType,
            category = when (templateType) {
                "WEB_APP" -> "WEB_APP"
                "KOTLIN_ANDROID" -> "MOBILE_ANDROID"
                "PYTHON_AGENT" -> "AI_ML"
                else -> "GENERAL"
            },
            containerProfile = "STRICT_SANDBOX",
            vibeMode = "PRODUCTION_ENGINEER",
            tagsCsv = ""
        )
    }

    fun createProject(
        name: String,
        description: String,
        templateType: String,
        category: String,
        containerProfile: String,
        vibeMode: String,
        tagsCsv: String = ""
    ) {
        viewModelScope.launch {
            val id = repository.createProject(
                accountId = _selectedAccountId.value,
                name = name,
                description = description,
                templateType = templateType,
                category = category,
                containerProfile = containerProfile,
                vibeMode = vibeMode,
                tagsCsv = tagsCsv
            )
            selectProject(id)
            showMessage("Provisioned containerized workspace '$name' ($category · $containerProfile)")
            if (templateType.equals("KOTLIN_ANDROID", ignoreCase = true) || category.equals("MOBILE_ANDROID", ignoreCase = true)) {
                _pendingApkWorkflowPrompt.value = PendingApkWorkflowPrompt(
                    projectId = id,
                    projectName = name.trim(),
                    branch = "main",
                    isPushFlow = false
                )
            }
        }
    }

    fun updateActiveProjectContainer(
        category: String,
        containerProfile: String,
        vibeMode: String,
        tagsCsv: String
    ) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            repository.updateProjectContainerConfig(projectId, category, containerProfile, vibeMode, tagsCsv)
            showMessage("Workspace updated: $category · $containerProfile · ${vibeMode.replace('_', ' ')}")
        }
    }

    fun setActiveProjectVibeMode(vibeMode: String) {
        val project = projects.value.find { it.id == _selectedProjectId.value } ?: return
        viewModelScope.launch {
            repository.updateProjectContainerConfig(
                projectId = project.id,
                category = project.category,
                containerProfile = project.containerProfile,
                vibeMode = vibeMode,
                tagsCsv = project.tagsCsv
            )
            showMessage("Vibe Mode -> ${vibeMode.replace('_', ' ')}")
        }
    }

    // --- Containerized Project Tasks & 1-Tap AI Dispatch ---
    fun upsertProjectTask(
        title: String,
        description: String,
        category: String,
        priority: String,
        assignedAgentName: String
    ) {
        val projectId = _selectedProjectId.value ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            repository.upsertTask(
                WorkspaceTaskEntity(
                    accountId = _selectedAccountId.value,
                    projectId = projectId,
                    title = cleanTitle,
                    description = description.trim(),
                    category = category,
                    priority = priority,
                    status = "BACKLOG",
                    assignedAgentName = assignedAgentName.ifBlank { "Aegis Primary Operator" }
                )
            )
            showMessage("Added isolated task '$cleanTitle'")
        }
    }

    fun updateTaskStatus(taskId: Long, status: String) {
        viewModelScope.launch {
            repository.updateTaskStatus(taskId, status)
            if (status.equals("DONE", ignoreCase = true)) {
                val completedTask = repository.getTaskById(taskId)
                if (completedTask != null) {
                    notificationManager.notifyMajorTaskCompleted(
                        accountId = _selectedAccountId.value,
                        agentName = completedTask.assignedAgentName.ifBlank { "Aegis Primary Operator" },
                        taskTitle = completedTask.title,
                        summary = "Marked [${completedTask.category} · ${completedTask.priority}] task DONE.",
                        actionTarget = "OPERATOR",
                        settings = settings.value
                    )
                }
            }
        }
    }

    fun deleteProjectTask(taskId: Long) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
            showMessage("Removed workspace task")
        }
    }

    fun dispatchTaskToOperator(task: WorkspaceTaskEntity) {
        viewModelScope.launch {
            repository.updateTaskStatus(task.id, "IN_PROGRESS")
            val prompt = buildString {
                append("Execute workspace task [${task.category} · ${task.priority}]: ${task.title}.")
                if (task.description.isNotBlank()) append("\nRequirements: ${task.description}")
                append("\nAssigned Lead: ${task.assignedAgentName}. Implement all required files cleanly inside this project container.")
            }
            sendOperatorCommand(prompt)
        }
    }

    fun refreshPreview() {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            if (_editorBuffer.value.isDirty && _editorBuffer.value.activeFilePath != null) {
                repository.saveFile(projectId, _editorBuffer.value.activeFilePath!!, _editorBuffer.value.content, actor = "IDE_PREVIEW")
                _editorBuffer.update { it.copy(isDirty = false) }
            }
            _previewConsole.value = emptyList()
            rebuildPreviewBundle(repository.getFilesOnce(projectId))
        }
    }

    fun appendPreviewConsole(line: String) { _previewConsole.update { (it + line).takeLast(40) } }

    private fun rebuildPreviewBundle(files: List<WorkspaceFileEntity>) {
        _previewHtml.value = EmbeddedWebIdeServer.bundleHtmlPreview(files.associate { it.relativePath to it.content })
    }

    private fun refreshDiagnostics(files: List<WorkspaceFileEntity>) {
        _diagnostics.value = files.flatMap { CodeDiagnosticsEngine.analyzeFile(it.relativePath, it.language, it.content) }
    }

    // --- Terminal ---
    fun runTerminalCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.equals("clear", ignoreCase = true)) { _terminalLogs.value = emptyList(); return }
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val activeUrl = if (webServerState.value.isRunning) webServerState.value.lanUrl ?: webServerState.value.loopbackUrl else null
            val entry = terminalEngine.execute(trimmed, projectId, settings.value, activeUrl)
            _terminalLogs.update { (it + entry).takeLast(60) }
        }
    }

    // --- Multi-Account GitHub Vault & Per-Project Dedicated Binding ---
    fun upsertGitHubAccount(account: GitHubAccountEntity) {
        viewModelScope.launch {
            val clean = account.copy(
                enterpriseAccountId = _selectedAccountId.value,
                providerType = account.providerType.trim().uppercase().ifBlank { "GITHUB" },
                apiBaseUrl = account.apiBaseUrl.trim(),
                label = account.label.trim().ifBlank { "${account.providerType} Account" },
                username = account.username.trim().removePrefix("@"),
                defaultOwner = account.defaultOwner.trim().removePrefix("@"),
                personalAccessToken = account.personalAccessToken.trim()
            )
            repository.upsertGitHubAccount(clean)
            showMessage("Saved ${clean.providerType} account '${clean.label}' (AES-256-GCM sealed, egress ${if (clean.allowEgress) "ON" else "LOCKED"})")
        }
    }

    fun deleteGitHubAccount(githubAccountId: Long) {
        viewModelScope.launch {
            repository.deleteGitHubAccount(githubAccountId)
            showMessage("Removed GitHub account and detached project bindings")
        }
    }

    fun assignGitHubAccountToActiveProject(githubAccountId: Long?) {
        val projectId = _selectedProjectId.value ?: return
        assignGitHubAccountToProject(projectId, githubAccountId)
    }

    fun assignGitHubAccountToProject(projectId: Long, githubAccountId: Long?) {
        viewModelScope.launch {
            repository.assignGitHubAccountToProject(projectId, githubAccountId, actor = "IDE_USER")
            val projectName = projects.value.find { it.id == projectId }?.name ?: "Project #$projectId"
            val label = githubAccountId?.let { id -> githubAccounts.value.find { it.id == id }?.label }
            showMessage(
                if (label != null) "'$projectName' bound exclusively to Git vault '$label'"
                else "'$projectName' set to Local-Only (no Git account assigned)"
            )
        }
    }

    fun reEncryptAllStoredTokens() {
        viewModelScope.launch {
            val upgraded = repository.reEncryptAllStoredTokens(_selectedAccountId.value)
            _ledgerStorageMetrics.value = repository.getCryptoLedgerStorageMetrics()
            showMessage(
                if (upgraded > 0) "Re-sealed $upgraded stored credential(s) with Android Keystore AES-256-GCM"
                else "All stored Git & platform credentials are already AES-256-GCM sealed"
            )
        }
    }

    fun verifyGitHubAccount(account: GitHubAccountEntity) {
        viewModelScope.launch {
            _isGithubBusy.value = true
            _githubStatus.value = "Verifying '${account.label}' against api.github.com..."
            try {
                when (val auth = githubClient.verifyAccount(settings.value, account)) {
                    is GitHubResult.Success -> {
                        _githubStatus.value = "[${account.label}] ${auth.message}"
                        when (val repos = githubClient.listRepositories(settings.value, account)) {
                            is GitHubResult.Success -> _githubRepos.value = repos.data
                            is GitHubResult.BlockedByZeroTrust -> _githubStatus.value = "ZERO-TRUST: ${repos.reason}"
                            is GitHubResult.Error -> _githubStatus.value = repos.message
                        }
                    }
                    is GitHubResult.BlockedByZeroTrust -> _githubStatus.value = "ZERO-TRUST: ${auth.reason}"
                    is GitHubResult.Error -> _githubStatus.value = auth.message
                }
            } finally {
                _isGithubBusy.value = false
            }
        }
    }

    fun saveGithubConfig(token: String, defaultOwner: String, allowEgress: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateGithubConfig(token, defaultOwner, allowEgress)
            showMessage("Saved GitHub integration policy locally")
        }
    }

    fun verifyGitHubConnection() {
        viewModelScope.launch {
            _isGithubBusy.value = true
            val projectId = _selectedProjectId.value
            val dedicated = projectId?.let { repository.resolveGitHubAccountForProject(_selectedAccountId.value, it) }
            _githubStatus.value = "Authenticating ${dedicated?.label ?: "default GitHub"} with api.github.com..."
            try {
                when (val auth = githubClient.verifyAccount(settings.value, dedicated)) {
                    is GitHubResult.Success -> {
                        _githubStatus.value = auth.message
                        when (val repos = githubClient.listRepositories(settings.value, dedicated)) {
                            is GitHubResult.Success -> _githubRepos.value = repos.data
                            is GitHubResult.BlockedByZeroTrust -> _githubStatus.value = "ZERO-TRUST: ${repos.reason}"
                            is GitHubResult.Error -> _githubStatus.value = repos.message
                        }
                    }
                    is GitHubResult.BlockedByZeroTrust -> _githubStatus.value = "ZERO-TRUST: ${auth.reason}"
                    is GitHubResult.Error -> _githubStatus.value = auth.message
                }
            } finally {
                _isGithubBusy.value = false
            }
        }
    }

    fun pullFromGitHub(ownerRepo: String, branch: String) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            _isGithubBusy.value = true
            val dedicated = repository.resolveGitHubAccountForProject(_selectedAccountId.value, projectId)
            _githubStatus.value = "Pulling $ownerRepo ($branch) via ${dedicated?.label ?: "unassigned account"}..."
            try {
                when (val r = githubClient.pullRepositoryIntoWorkspace(settings.value, projectId, ownerRepo, branch, account = dedicated)) {
                    is GitHubResult.Success -> {
                        _githubStatus.value = r.message
                        showMessage(r.message)
                    }
                    is GitHubResult.BlockedByZeroTrust -> _githubStatus.value = "ZERO-TRUST: ${r.reason}"
                    is GitHubResult.Error -> _githubStatus.value = r.message
                }
            } finally {
                _isGithubBusy.value = false
            }
        }
    }

    fun pushToGitHub(ownerRepo: String, branch: String, commitMsg: String) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            _isGithubBusy.value = true
            val dedicated = repository.resolveGitHubAccountForProject(_selectedAccountId.value, projectId, instructionHint = commitMsg)
            _githubStatus.value = "Committing & pushing to $ownerRepo@$branch via ${dedicated?.label ?: "unassigned account"}..."
            try {
                val files = repository.getFilesOnce(projectId)
                when (val r = githubClient.pushWorkspaceToGitHub(settings.value, projectId, ownerRepo, branch, files, commitMsg, account = dedicated)) {
                    is GitHubResult.Success -> {
                        _githubStatus.value = r.message
                        showMessage(r.message)
                    }
                    is GitHubResult.BlockedByZeroTrust -> _githubStatus.value = "ZERO-TRUST: ${r.reason}"
                    is GitHubResult.Error -> _githubStatus.value = r.message
                }
            } finally {
                _isGithubBusy.value = false
            }
        }
    }

    fun saveAndTriggerWebhook(url: String) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            prefsRepo.updateWebhookDeployUrl(url)
            val project = repository.getProjectById(projectId) ?: return@launch
            val snap = repository.createSnapshot(projectId, "Pre-deploy webhook snapshot", actor = "DEPLOY")
            val updatedSettings = settings.value.copy(webhookDeployUrl = url.trim())
            when (val res = githubClient.triggerDeployWebhook(updatedSettings, project.name, snap.commitHash)) {
                is GitHubResult.Success -> showMessage(res.message)
                is GitHubResult.BlockedByZeroTrust -> showMessage("ZERO-TRUST: ${res.reason}")
                is GitHubResult.Error -> showMessage(res.message)
            }
        }
    }

    // --- AI Management & Autonomous GitHub / Connected Platforms DevOps ---
    fun updateAiOpsPolicy(policy: AiOpsPolicyEntity) {
        viewModelScope.launch {
            repository.saveAiOpsPolicy(policy.copy(accountId = _selectedAccountId.value))
            showMessage("AI Ops governance updated (${policy.autonomyMode.replace('_', ' ')})")
        }
    }

    fun toggleEmergencyFreeze() {
        viewModelScope.launch {
            val current = repository.getOrCreateAiOpsPolicy(_selectedAccountId.value)
            val nextMode = if (current.autonomyMode == "EMERGENCY_FREEZE") "SUPERVISED_APPROVAL" else "EMERGENCY_FREEZE"
            repository.saveAiOpsPolicy(current.copy(autonomyMode = nextMode))
            showMessage(
                if (nextMode == "EMERGENCY_FREEZE") "AI OPS FROZEN: Autonomous remote pipelines halted"
                else "AI Ops resumed in Supervised Approval mode"
            )
        }
    }

    fun upsertConnectedPlatform(platform: ConnectedPlatformEntity) {
        viewModelScope.launch {
            repository.upsertConnectedPlatform(platform.copy(accountId = _selectedAccountId.value))
            showMessage("Saved connector '${platform.name}'")
        }
    }

    fun deleteConnectedPlatform(platformId: Long) {
        viewModelScope.launch {
            repository.deleteConnectedPlatform(platformId)
            showMessage("Removed connected platform")
        }
    }

    fun probeConnectedPlatform(platform: ConnectedPlatformEntity) {
        viewModelScope.launch {
            _isOpsBusy.value = true
            _opsLiveStatus.value = "Probing ${platform.name} through Zero-Trust Firewall..."
            try {
                val dedicatedGh = _selectedProjectId.value?.let {
                    repository.resolveGitHubAccountForProject(_selectedAccountId.value, it)
                }
                when (val r = platformClient.probePlatform(platform, settings.value, githubAccount = dedicatedGh)) {
                    is PlatformDispatchResult.Success -> {
                        _opsLiveStatus.value = r.message
                        showMessage(r.message)
                    }
                    is PlatformDispatchResult.BlockedByZeroTrust -> {
                        _opsLiveStatus.value = "ZERO-TRUST: ${r.reason}"
                        showMessage("ZERO-TRUST: ${r.reason}")
                    }
                    is PlatformDispatchResult.Error -> {
                        _opsLiveStatus.value = r.message
                        showMessage(r.message)
                    }
                }
            } finally {
                _isOpsBusy.value = false
            }
        }
    }

    fun dispatchConnectedPlatform(platform: ConnectedPlatformEntity) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            _isOpsBusy.value = true
            _opsLiveStatus.value = "Dispatching ${platform.name} (${platform.environmentLabel})..."
            try {
                val project = repository.getProjectById(projectId) ?: return@launch
                val dedicatedGh = repository.resolveGitHubAccountForProject(_selectedAccountId.value, projectId)
                val snap = repository.createSnapshot(projectId, "Pre-dispatch ${platform.name}", actor = "PLATFORM_OPS")
                when (val r = platformClient.dispatchPlatformDeploy(
                    platform = platform,
                    settings = settings.value,
                    projectName = project.name,
                    repoSlug = project.githubRepo,
                    branch = project.githubBranch.ifBlank { "main" },
                    commitHash = snap.commitHash,
                    actor = "OPS_MANUAL",
                    githubAccount = dedicatedGh
                )) {
                    is PlatformDispatchResult.Success -> {
                        _opsLiveStatus.value = r.message
                        showMessage(r.message)
                    }
                    is PlatformDispatchResult.BlockedByZeroTrust -> {
                        _opsLiveStatus.value = "ZERO-TRUST: ${r.reason}"
                        showMessage("ZERO-TRUST: ${r.reason}")
                    }
                    is PlatformDispatchResult.Error -> {
                        _opsLiveStatus.value = r.message
                        showMessage(r.message)
                    }
                }
            } finally {
                _isOpsBusy.value = false
            }
        }
    }

    fun launchOpsPlaybook(
        playbook: OpsPipelinePlaybook,
        repoOverride: String,
        branchOverride: String,
        commitMsg: String
    ) {
        val projectId = _selectedProjectId.value ?: return
        if (_isOpsBusy.value) return
        viewModelScope.launch {
            _isOpsBusy.value = true
            _opsLiveStatus.value = "Running '${playbook.title}'..."
            try {
                if (repoOverride.isNotBlank()) {
                    repository.linkGithubRepo(projectId, repoOverride.trim(), branchOverride.trim().ifBlank { "main" })
                }
                val currentSettings = settings.value
                val result = devOpsEngine.launchPlaybook(
                    accountId = _selectedAccountId.value,
                    projectId = projectId,
                    playbook = playbook,
                    initiatedBy = "OPS_CONSOLE",
                    repoOverride = repoOverride,
                    branchOverride = branchOverride,
                    commitMessage = commitMsg,
                    workforce = workforce.value,
                    settings = currentSettings
                )
                emitOpsRunDeviceAlert(result.entity, currentSettings)
                _opsLiveStatus.value = "${result.entity.status}: ${result.entity.summary}"
                showMessage(result.entity.summary)
            } catch (t: Throwable) {
                val errMsg = t.message ?: "Autonomous DevOps playbook failed"
                notificationManager.notifyCriticalError(
                    accountId = _selectedAccountId.value,
                    agentName = "Autonomous DevOps",
                    errorTitle = playbook.title,
                    errorDetails = errMsg,
                    actionTarget = "AI_OPS",
                    settings = settings.value
                )
                showMessage("Playbook error: $errMsg")
            } finally {
                _isOpsBusy.value = false
            }
        }
    }

    fun approveOpsRun(runId: Long) {
        if (_isOpsBusy.value) return
        viewModelScope.launch {
            _isOpsBusy.value = true
            _opsLiveStatus.value = "Executing approved DevOps run #$runId..."
            try {
                val currentSettings = settings.value
                val res = devOpsEngine.approveAndExecuteRun(runId, workforce.value, currentSettings)
                if (res != null) {
                    emitOpsRunDeviceAlert(res.entity, currentSettings)
                    _opsLiveStatus.value = "${res.entity.status}: ${res.entity.summary}"
                    showMessage(res.entity.summary)
                }
            } catch (t: Throwable) {
                val errMsg = t.message ?: "Approved pipeline failed"
                notificationManager.notifyCriticalError(
                    accountId = _selectedAccountId.value,
                    agentName = "Autonomous DevOps",
                    errorTitle = "Pipeline #$runId failed",
                    errorDetails = errMsg,
                    actionTarget = "AI_OPS",
                    settings = settings.value
                )
                showMessage("Pipeline error: $errMsg")
            } finally {
                _isOpsBusy.value = false
            }
        }
    }

    private suspend fun emitOpsRunDeviceAlert(run: AutonomousOpsRunEntity, currentSettings: SovereignSettings) {
        when (run.status.uppercase()) {
            "PENDING_APPROVAL" -> notificationManager.notifyManualInputRequired(
                accountId = _selectedAccountId.value,
                agentName = run.assignedAgent.ifBlank { "Autonomous DevOps" },
                promptTitle = "Approve ${run.title}",
                reason = "${run.summary} Open AI Ops to approve or reject.",
                actionTarget = "AI_OPS",
                settings = currentSettings
            )

            "SUCCEEDED" -> notificationManager.notifyMajorTaskCompleted(
                accountId = _selectedAccountId.value,
                agentName = run.assignedAgent.ifBlank { "Autonomous DevOps" },
                taskTitle = run.title,
                summary = run.summary,
                actionTarget = "AI_OPS",
                settings = currentSettings
            )

            "FAILED", "PARTIAL_BLOCKED" -> notificationManager.notifyCriticalError(
                accountId = _selectedAccountId.value,
                agentName = run.assignedAgent.ifBlank { "Autonomous DevOps" },
                errorTitle = run.title,
                errorDetails = run.summary,
                actionTarget = "AI_OPS",
                settings = currentSettings
            )
        }
    }

    fun rejectOpsRun(runId: Long) {
        viewModelScope.launch {
            devOpsEngine.rejectRun(runId)
            showMessage("Rejected queued DevOps run #$runId")
        }
    }

    fun clearOpsRuns() {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            repository.clearOpsRunsForProject(projectId)
            showMessage("Cleared pipeline run history")
        }
    }

    fun generateCiWorkflowFile() {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val saved = devOpsEngine.generateCiWorkflowForProject(projectId)
            if (saved != null) {
                openFileInternal(saved)
                showMessage("Generated ${saved.relativePath} in workspace")
            }
        }
    }

    fun refreshGitHubDevOpsTelemetry(repoSlug: String) {
        val clean = repoSlug.trim()
        if (clean.isBlank()) {
            showMessage("Enter a GitHub repository (owner/repo) first")
            return
        }
        viewModelScope.launch {
            _isOpsBusy.value = true
            val dedicatedGh = _selectedProjectId.value?.let {
                repository.resolveGitHubAccountForProject(_selectedAccountId.value, it)
            }
            _opsLiveStatus.value = "Syncing $clean via ${dedicatedGh?.label ?: "unassigned GitHub account"}..."
            try {
                _selectedProjectId.value?.let { pid ->
                    val currentBranch = projects.value.find { it.id == pid }?.githubBranch?.ifBlank { "main" } ?: "main"
                    repository.linkGithubRepo(pid, clean, currentBranch)
                }
                val s = settings.value
                var statusSummary = ""
                when (val b = githubClient.listBranches(s, clean, account = dedicatedGh)) {
                    is GitHubResult.Success -> { _githubBranches.value = b.data; statusSummary = b.message }
                    is GitHubResult.BlockedByZeroTrust -> { _opsLiveStatus.value = "ZERO-TRUST: ${b.reason}"; return@launch }
                    is GitHubResult.Error -> statusSummary = b.message
                }
                when (val pr = githubClient.listPullRequests(s, clean, account = dedicatedGh)) {
                    is GitHubResult.Success -> _githubPullRequests.value = pr.data
                    else -> {}
                }
                when (val wf = githubClient.listWorkflowRuns(s, clean, account = dedicatedGh)) {
                    is GitHubResult.Success -> _githubWorkflowRuns.value = wf.data
                    else -> {}
                }
                when (val iss = githubClient.listOpenIssues(s, clean, account = dedicatedGh)) {
                    is GitHubResult.Success -> _githubIssues.value = iss.data
                    else -> {}
                }
                _opsLiveStatus.value = "Synced $clean (${dedicatedGh?.label ?: "default"}) — ${_githubBranches.value.size} branches, ${_githubPullRequests.value.size} PRs, ${_githubWorkflowRuns.value.size} Actions runs, ${_githubIssues.value.size} issues" +
                    if (statusSummary.contains("HTTP")) " ($statusSummary)" else ""
            } finally {
                _isOpsBusy.value = false
            }
        }
    }

    fun dispatchGitHubWorkflow(repoSlug: String, workflowFile: String, branch: String) {
        viewModelScope.launch {
            _isOpsBusy.value = true
            val dedicatedGh = _selectedProjectId.value?.let {
                repository.resolveGitHubAccountForProject(_selectedAccountId.value, it)
            }
            _opsLiveStatus.value = "Dispatching $workflowFile on $repoSlug@$branch via ${dedicatedGh?.label ?: "unassigned"}..."
            try {
                when (val r = githubClient.triggerWorkflowDispatch(settings.value, repoSlug, workflowFile, branch, account = dedicatedGh)) {
                    is GitHubResult.Success -> {
                        _opsLiveStatus.value = r.message
                        showMessage(r.message)
                        refreshGitHubDevOpsTelemetry(repoSlug)
                    }
                    is GitHubResult.BlockedByZeroTrust -> {
                        _opsLiveStatus.value = "ZERO-TRUST: ${r.reason}"
                        showMessage("ZERO-TRUST: ${r.reason}")
                    }
                    is GitHubResult.Error -> {
                        _opsLiveStatus.value = r.message
                        showMessage(r.message)
                    }
                }
            } finally {
                _isOpsBusy.value = false
            }
        }
    }

    fun handoffIssueToOperator(issue: GitHubIssueInfo) {
        val prompt = "Resolve GitHub Issue #${issue.number}: ${issue.title} (reported by @${issue.author}). Design the fix, update workspace files, and verify zero-trust security."
        sendOperatorCommand(prompt)
        showMessage("Dispatched Issue #${issue.number} to Primary Operator")
    }

    // --- Live Design System, Debounced Auto-Save & 4 User-Custom Color Preset Slots ---
    fun previewDesignCustomization(design: DesignCustomization) {
        _liveDesignDraft.value = design
        val current = persistedSettings.value
        if (current.autoSaveOnChange) {
            designAutoSaveWriter.schedule(design, current.autoSaveDebounceMs)
        }
    }

    fun discardDesignDraft() {
        designAutoSaveWriter.cancel()
        _liveDesignDraft.value = null
        showMessage("Reverted unsaved color & font changes")
    }

    fun updateAutoSaveOnChange(enabled: Boolean, debounceMs: Long = persistedSettings.value.autoSaveDebounceMs) {
        val clampedMs = debounceMs.coerceIn(250L, 5000L)
        viewModelScope.launch {
            prefsRepo.updateAutoSaveOnChange(enabled, clampedMs)
            val currentDraft = _liveDesignDraft.value
            if (enabled && currentDraft != null) {
                designAutoSaveWriter.schedule(currentDraft, clampedMs)
            } else if (!enabled) {
                designAutoSaveWriter.cancel()
            }
            val delayLabel = if (clampedMs >= 1000L) "${clampedMs / 1000.0}s" else "${clampedMs}ms"
            showMessage(
                if (enabled) "Auto-save on change ON ($delayLabel DataStore debounce)"
                else "Auto-save on change OFF (manual Save mode)"
            )
        }
    }

    fun saveDesignCustomization(design: DesignCustomization) {
        designAutoSaveWriter.cancel()
        _liveDesignDraft.value = design
        viewModelScope.launch {
            val normalized = persistDesignCustomizationInternal(design, isAutoSave = false)
            showMessage("Saved colors & fonts (${normalized.fontOption.displayName} · ${normalized.fontSizeSp}sp)")
        }
    }

    private suspend fun persistDesignCustomizationInternal(
        design: DesignCustomization,
        isAutoSave: Boolean
    ): DesignCustomization {
        val normalized = design.copy(
            primaryHex = DesignCustomization.normalizeHexOrDefault(design.primaryHex, "#E5E7EB"),
            secondaryHex = DesignCustomization.normalizeHexOrDefault(design.secondaryHex, "#9CA3AF"),
            canvasHex = DesignCustomization.normalizeHexOrDefault(design.canvasHex, "#0B0D10"),
            surfaceHex = DesignCustomization.normalizeHexOrDefault(design.surfaceHex, "#14171D"),
            accentHex = DesignCustomization.normalizeHexOrDefault(design.accentHex, "#D1D5DB"),
            fontSizeSp = design.fontSizeSp.coerceIn(9, 18)
        )
        prefsRepo.updateDesignCustomization(normalized)
        // Clear draft only if no newer live edits arrived while the DataStore write was in flight
        if (_liveDesignDraft.value == design || _liveDesignDraft.value == normalized) {
            _liveDesignDraft.value = null
        }
        repository.recordAgentCommandLog(
            AgentCommandLogEntity(
                accountId = _selectedAccountId.value,
                projectId = _selectedProjectId.value ?: 0L,
                agentName = "Design Studio",
                actionType = if (isAutoSave) "DESIGN_AUTOSAVE" else "DESIGN_SAVE",
                commandInput = "${if (isAutoSave) "Debounced Auto-Save" else "Save"} Colors & Fonts (${normalized.fontOption.displayName} ${normalized.fontSizeSp}sp)",
                target = "${normalized.primaryHex}/${normalized.canvasHex}/${normalized.surfaceHex}",
                status = "SUCCESS",
                detailSummary = "Persisted 5-color palette, ${normalized.fontOption.displayName} at ${normalized.fontSizeSp}sp, and ${normalized.cornerStyle.displayName} corners.",
                auditPayload = normalized.toJsonString(),
                durationMs = 1L
            )
        )
        return normalized
    }

    fun updateDesignCustomization(design: DesignCustomization) {
        saveDesignCustomization(design)
    }

    fun saveCustomColorPreset(slotIndex: Int, name: String, design: DesignCustomization) {
        if (slotIndex !in 0 until DesignCustomization.CUSTOM_PRESET_SLOT_COUNT) return
        designAutoSaveWriter.cancel()
        val normalized = design.copy(
            primaryHex = DesignCustomization.normalizeHexOrDefault(design.primaryHex, "#E5E7EB"),
            secondaryHex = DesignCustomization.normalizeHexOrDefault(design.secondaryHex, "#9CA3AF"),
            canvasHex = DesignCustomization.normalizeHexOrDefault(design.canvasHex, "#0B0D10"),
            surfaceHex = DesignCustomization.normalizeHexOrDefault(design.surfaceHex, "#14171D"),
            accentHex = DesignCustomization.normalizeHexOrDefault(design.accentHex, "#D1D5DB"),
            fontSizeSp = design.fontSizeSp.coerceIn(9, 18)
        )
        val cleanName = name.trim().ifBlank { "Preset ${slotIndex + 1}" }
        _liveDesignDraft.value = normalized
        viewModelScope.launch {
            prefsRepo.saveCustomColorPreset(slotIndex, cleanName, normalized)
            prefsRepo.updateDesignCustomization(normalized)
            if (_liveDesignDraft.value == normalized) {
                _liveDesignDraft.value = null
            }
            repository.recordAgentCommandLog(
                AgentCommandLogEntity(
                    accountId = _selectedAccountId.value,
                    projectId = _selectedProjectId.value ?: 0L,
                    agentName = "Design Studio",
                    actionType = "DESIGN_PRESET_SAVE",
                    commandInput = "Save custom preset '$cleanName' to Slot ${slotIndex + 1}",
                    target = "Preset Slot ${slotIndex + 1}",
                    status = "SUCCESS",
                    detailSummary = "Saved '$cleanName' (${normalized.primaryHex}, ${normalized.canvasHex}, ${normalized.fontOption.displayName} ${normalized.fontSizeSp}sp).",
                    auditPayload = normalized.toJsonString(),
                    durationMs = 1L
                )
            )
            showMessage("Saved '$cleanName' to Preset Slot ${slotIndex + 1}")
        }
    }

    fun applyCustomColorPreset(slot: CustomColorPresetSlot) {
        val targetDesign = slot.design ?: return
        saveDesignCustomization(targetDesign)
        showMessage("Applied & saved '${slot.displayTitle}'")
    }

    fun clearCustomColorPreset(slotIndex: Int) {
        if (slotIndex !in 0 until DesignCustomization.CUSTOM_PRESET_SLOT_COUNT) return
        viewModelScope.launch {
            prefsRepo.clearCustomColorPreset(slotIndex)
            showMessage("Cleared Preset Slot ${slotIndex + 1}")
        }
    }

    // --- Snapshots & SAF Import/Export ---
    fun commitSnapshot(message: String) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val snap = repository.createSnapshot(projectId, message, actor = "IDE_USER")
            showMessage("Snapshot ${snap.commitHash} sealed (${snap.fileCount} files)")
        }
    }

    fun restoreSnapshot(snapshotId: Long) {
        viewModelScope.launch {
            val count = repository.restoreSnapshot(snapshotId)
            val pid = _selectedProjectId.value
            if (pid != null) {
                val files = repository.getFilesOnce(pid)
                files.firstOrNull()?.let { openFileInternal(it) }
                rebuildPreviewBundle(files)
            }
            showMessage("Restored $count files from local snapshot")
        }
    }

    fun importFileFromUri(uri: Uri) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    var name = "imported_file.txt"
                    resolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && c.moveToFirst()) name = c.getString(idx) ?: name
                    }
                    val safeName = ZeroTrustGuard.sanitizeRelativePath(name) ?: "imported_${System.currentTimeMillis()}.txt"
                    val content = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    safeName to content
                }
            }
            result.onSuccess { (safeName, content) ->
                val saved = repository.saveFile(projectId, safeName, content, actor = "SAF_IMPORT")
                openFileInternal(saved)
                showMessage("Imported $safeName")
            }.onFailure { showMessage("Import failed: ${it.message}") }
        }
    }

    fun exportProjectZipToUri(uri: Uri) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val project = repository.getProjectById(projectId) ?: return@launch
            val files = repository.getFilesOnce(projectId)
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val out = getApplication<Application>().contentResolver.openOutputStream(uri) ?: error("Cannot open stream")
                    out.use { sandbox.exportProjectToZip(project.name, files, it) }
                }
            }
            outcome.onSuccess {
                repository.logAudit("SANDBOX", "IDE_USER", project.name, "ALLOW", "Exported ${files.size} files as ZIP")
                showMessage("Exported '${project.name}' (${files.size} files) to ZIP")
            }.onFailure { showMessage("Export failed: ${it.message}") }
        }
    }

    // --- Embedded Web App Server ---
    fun toggleWebServer(port: Int, bindLan: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateWebServerConfig(port, bindLan)
            if (webServerState.value.isRunning) {
                webServer.stop()
                showMessage("Web App server stopped")
            } else {
                webServer.start(port, bindLan)
                if (webServerState.value.isRunning) showMessage("Web App live on port $port")
            }
        }
    }

    fun restartWebServerWithConfig(port: Int, bindLan: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateWebServerConfig(port, bindLan)
            if (webServerState.value.isRunning) {
                webServer.start(port, bindLan)
                showMessage("Web App rebound to ${if (bindLan) "LAN 0.0.0.0" else "Loopback 127.0.0.1"}:$port")
            }
        }
    }

    fun rotateWebToken() {
        webServer.rotateToken()
        showMessage("256-bit Web App token rotated")
    }

    fun activateKillSwitch() {
        webServer.emergencyKillSwitch()
        viewModelScope.launch {
            prefsRepo.updateAirGap(true)
            showMessage("KILL SWITCH: Web server terminated, token revoked, Air-Gap locked ON")
        }
    }

    // --- Zero-Trust & Local LLM Preferences ---
    fun setAirGapEnforced(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateAirGap(enabled)
            repository.logAudit(
                category = if (enabled) "EGRESS_BLOCK" else "EGRESS_ALLOW",
                actor = "IDE_USER",
                target = "master_air_gap",
                verdict = "INFO",
                details = if (enabled) "Master Air-Gap LOCKED ON" else "Zero-Trust Allowlist Bridge enabled"
            )
        }
    }

    fun setAllowLanLlm(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateAllowLanLlm(enabled) }
    }

    fun saveLlmConfig(
        provider: LlmProviderType,
        endpointUrl: String,
        modelName: String,
        bearerToken: String,
        hostAllowlist: String
    ) {
        viewModelScope.launch {
            prefsRepo.updateLlmConfig(provider, endpointUrl, modelName, bearerToken, hostAllowlist)
            showMessage("Saved local LLM runtime policy")
        }
    }

    fun updateEditorPreferences(fontSizeSp: Int, wordWrap: Boolean, autoApply: Boolean) {
        val current = persistedSettings.value
        if (current.autoSaveOnChange) {
            editorPrefsAutoSaveWriter.schedule(
                EditorPrefsDraft(fontSizeSp, wordWrap, autoApply),
                current.autoSaveDebounceMs
            )
        } else {
            editorPrefsAutoSaveWriter.cancel()
            viewModelScope.launch { prefsRepo.updateEditorPrefs(fontSizeSp, wordWrap, autoApply) }
        }
    }

    fun discoverLocalModels() {
        viewModelScope.launch {
            _discoveryStatus.value = "Probing local runtime through Zero-Trust Firewall..."
            when (val res = llmClient.discoverModels(settings.value)) {
                is ModelDiscoveryResult.Success -> {
                    _discoveredModels.value = res.models
                    _discoveryStatus.value = if (res.models.isEmpty()) "Connected, no models reported." else "Discovered ${res.models.size} local model(s)."
                }
                is ModelDiscoveryResult.BlockedByZeroTrust -> _discoveryStatus.value = "ZERO-TRUST BLOCK: ${res.reason}"
                is ModelDiscoveryResult.Error -> _discoveryStatus.value = res.message
            }
        }
    }

    fun clearAuditLogs() {
        viewModelScope.launch {
            repository.clearAuditLogs()
            showMessage("Cleared local audit ledger")
        }
    }

    // --- Direct Local .gguf / .py / Script Upload & Auto-Setup + Heavy AI Controls ---
    fun uploadLocalRuntimeFiles(uris: List<Uri>) {
        if (uris.isEmpty() || _isRuntimeBusy.value) return
        viewModelScope.launch {
            _isRuntimeBusy.value = true
            try {
                val summary = runtimeAssetManager.ingestAndAutoSetupUris(
                    accountId = _selectedAccountId.value,
                    projectId = _selectedProjectId.value,
                    uris = uris,
                    settings = settings.value
                )
                summary.activatedGguf?.let { gguf ->
                    val slug = gguf.fileName.substringBeforeLast('.').lowercase().replace(Regex("[^a-z0-9._-]+"), "-")
                    prefsRepo.updateActiveGgufModel(slug, gguf.localPath)
                }
                val refreshedSettings = prefsRepo.getSettingsOnce()
                modelBridge.scanAndSyncFolder(
                    accountId = _selectedAccountId.value,
                    treeUriString = refreshedSettings.ggufFolderUri,
                    folderLabel = refreshedSettings.ggufFolderLabel,
                    currentSettings = refreshedSettings
                )
                showMessage(summary.message)
            } finally {
                _isRuntimeBusy.value = false
            }
        }
    }

    // --- Local .gguf Folder Scanner & Model-Switching Bridge ---
    fun bindGgufModelsFolder(treeUri: Uri) {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            runCatching {
                resolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val label = runCatching {
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                docId.substringAfter(':', docId).ifBlank { "Local GGUF Models Folder" }
            }.getOrDefault("Local GGUF Models Folder")
            prefsRepo.updateGgufFolder(treeUri.toString(), label)
            rescanGgufFolder(overrideUri = treeUri.toString(), overrideLabel = label)
        }
    }

    fun rescanGgufFolder(overrideUri: String? = null, overrideLabel: String? = null) {
        if (_isScanningGgufFolder.value) return
        viewModelScope.launch {
            _isScanningGgufFolder.value = true
            try {
                val cur = prefsRepo.getSettingsOnce()
                val uri = overrideUri ?: cur.ggufFolderUri
                val label = overrideLabel ?: cur.ggufFolderLabel
                val result = modelBridge.scanAndSyncFolder(
                    accountId = _selectedAccountId.value,
                    treeUriString = uri,
                    folderLabel = label,
                    currentSettings = cur
                )
                val msg = when {
                    result.error != null -> result.error
                    result.models.isEmpty() -> "Scanned '${result.folderLabel}': no .gguf files detected yet."
                    result.invalidCount > 0 -> "Scanned '${result.folderLabel}': ${result.validCount} verified .gguf, ${result.invalidCount} invalid rejected."
                    else -> "Scanned '${result.folderLabel}': ${result.validCount} verified .gguf model(s) ready for switching."
                }
                showMessage(msg)
            } finally {
                _isScanningGgufFolder.value = false
            }
        }
    }

    fun selectGgufModelForBridge(model: DetectedGgufModel) {
        viewModelScope.launch {
            val outcome = modelBridge.selectModel(
                accountId = _selectedAccountId.value,
                model = model,
                reason = "Manual model switch via GGUF Bridge",
                actor = "IDE_USER"
            )
            outcome.onSuccess { selected ->
                val updated = prefsRepo.getSettingsOnce()
                val sync = llmClient.syncSwitchedModelWithRuntime(updated, selected)
                showMessage(sync.message)
            }.onFailure { err ->
                showMessage(err.message ?: "Unable to switch to invalid GGUF file.")
            }
        }
    }

    fun setGgufAutoSwitch(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateGgufAutoSwitch(enabled)
            showMessage(
                if (enabled) "Auto model-switching ENABLED during agent execution"
                else "Auto model-switching DISABLED (pinned to active GGUF model)"
            )
        }
    }

    fun activateRuntimeAsset(asset: LocalRuntimeAssetEntity) {
        viewModelScope.launch {
            if (asset.assetType == "GGUF_MODEL") {
                val activated = repository.activateGgufModel(_selectedAccountId.value, asset.id)
                if (activated != null) {
                    val slug = activated.fileName.substringBeforeLast('.').lowercase().replace(Regex("[^a-z0-9._-]+"), "-")
                    prefsRepo.updateActiveGgufModel(slug, activated.localPath)
                    val cur = prefsRepo.getSettingsOnce()
                    modelBridge.scanAndSyncFolder(_selectedAccountId.value, cur.ggufFolderUri, cur.ggufFolderLabel, cur)
                    showMessage("Activated local model '${activated.fileName}'")
                }
            } else {
                val next = !asset.isActive
                repository.toggleRuntimeAssetActive(asset.id, next)
                showMessage("${if (next) "Activated" else "Paused"} runtime tool '${asset.fileName}'")
            }
        }
    }

    fun deleteRuntimeAsset(assetId: Long) {
        viewModelScope.launch {
            repository.deleteRuntimeAsset(assetId)
            showMessage("Removed local runtime asset")
        }
    }

    fun updateHeavyAiControls(
        masterSystemPrompt: String,
        temperature: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float,
        contextWindowTokens: Int,
        maxOutputTokens: Int,
        gpuOffloadLayers: Int,
        cpuThreads: Int,
        deterministicSeed: Int,
        fullThinkingEnabled: Boolean,
        reasoningEffort: ReasoningEffortLevel
    ) {
        viewModelScope.launch {
            prefsRepo.updateHeavyAiControls(
                masterSystemPrompt = masterSystemPrompt,
                temperature = temperature,
                topP = topP,
                topK = topK,
                repeatPenalty = repeatPenalty,
                contextWindowTokens = contextWindowTokens,
                maxOutputTokens = maxOutputTokens,
                gpuOffloadLayers = gpuOffloadLayers,
                cpuThreads = cpuThreads,
                deterministicSeed = deterministicSeed,
                fullThinkingEnabled = fullThinkingEnabled,
                reasoningEffort = reasoningEffort
            )
            showMessage("Saved heavy AI controls & master system prompt")
        }
    }

    // --- Full AI Thinking Traces & 6-Hour Auto-Export Backup ---
    fun saveBackupScheduleConfig(
        autoBackupEnabled: Boolean,
        intervalHours: Int,
        emailRecipient: String,
        emailRelayUrl: String,
        emailRelayToken: String,
        allowEmailRelayEgress: Boolean
    ) {
        viewModelScope.launch {
            prefsRepo.updateBackupScheduleConfig(
                autoBackupEnabled = autoBackupEnabled,
                intervalHours = intervalHours,
                emailRecipient = emailRecipient,
                emailRelayUrl = emailRelayUrl,
                emailRelayToken = emailRelayToken,
                allowEmailRelayEgress = allowEmailRelayEgress
            )
            TraceBackupExportManager.schedulePeriodicBackup(
                context = getApplication(),
                enabled = autoBackupEnabled,
                intervalHours = intervalHours
            )
            showMessage(
                if (autoBackupEnabled) "Scheduled auto-backup every ${intervalHours}h -> ${emailRecipient.ifBlank { "iconickass@proton.me" }}"
                else "Paused scheduled trace backups"
            )
        }
    }

    fun bindSamsungBackupFolder(treeUri: Uri) {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            runCatching {
                resolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val label = runCatching {
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                docId.substringAfter(':', docId).ifBlank { "Samsung Backup Folder" }
            }.getOrDefault("Samsung Backup Folder")
            prefsRepo.updateSamsungBackupFolder(treeUri.toString(), label)
            showMessage("Dedicated Samsung backup folder linked: $label")
        }
    }

    fun exportTracesBackupNow(onShareReady: ((Uri) -> Unit)? = null) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            try {
                val outcome = traceBackupManager.exportFullTraceBundle("MANUAL_EXPORT", settings.value)
                _latestBackupShareUri.value = outcome.shareUri
                notificationManager.emit(
                    accountId = _selectedAccountId.value,
                    category = "BACKUP",
                    severity = "SUCCESS",
                    title = "Backup Archive Sealed",
                    message = outcome.summary,
                    actionTarget = "ENTERPRISE",
                    settings = settings.value
                )
                showMessage(outcome.summary)
                if (onShareReady != null && outcome.shareUri != null) {
                    onShareReady(outcome.shareUri)
                }
            } finally {
                _isBackupBusy.value = false
            }
        }
    }

    fun triggerWorkManagerBackupNow() {
        TraceBackupExportManager.enqueueImmediateWorkManagerBackup(getApplication())
        showMessage("Queued WorkManager ZIP backup & external transmission")
    }

    fun clearAiTraces() {
        viewModelScope.launch {
            repository.clearAiTraces()
            showMessage("Cleared local AI thinking trace history")
        }
    }

    // --- Cryptographic Audit Ledger Verification & Manual Maintenance ---
    fun verifyCryptoLedgerIntegrity() {
        viewModelScope.launch {
            val report = repository.verifyCryptoAuditLedgerIntegrity()
            _ledgerVerification.value = report
            _ledgerStorageMetrics.value = repository.getCryptoLedgerStorageMetrics()
            if (!report.isIntact) {
                notificationManager.notifyCriticalError(
                    accountId = _selectedAccountId.value,
                    agentName = "Cryptographic Ledger",
                    errorTitle = "Hash chain mismatch",
                    errorDetails = "SHA-256 verification failed at sequence #${report.brokenAtSequence}. Inspect audit ledger immediately.",
                    actionTarget = "ENTERPRISE",
                    settings = settings.value
                )
            }
            showMessage(
                if (report.isIntact) "SHA-256 Ledger INTACT (${report.totalEntries} blocks, head ${report.headHash.take(12)})"
                else "ALERT: Ledger hash mismatch at block #${report.brokenAtSequence}"
            )
        }
    }

    fun prepareLedgerArchiveAction(
        mode: String,
        keepLatestCount: Int = 50,
        clearSecurityLogs: Boolean = false,
        clearAiTraces: Boolean = false
    ) {
        pendingLedgerArchiveAction = PendingLedgerArchiveAction(
            mode = mode,
            keepLatestCount = keepLatestCount,
            clearSecurityLogs = clearSecurityLogs,
            clearAiTraces = clearAiTraces
        )
    }

    fun executeLedgerArchiveToUri(uri: Uri) {
        val action = pendingLedgerArchiveAction ?: PendingLedgerArchiveAction(mode = "ARCHIVE_ONLY")
        pendingLedgerArchiveAction = null
        viewModelScope.launch {
            val allEntries = repository.getAllCryptoLedgerAsc()
            if (allEntries.isEmpty()) {
                showMessage("Cryptographic Audit Ledger is already empty")
                return@launch
            }
            val entriesToArchive = when (action.mode) {
                "ARCHIVE_AND_PRUNE" -> {
                    val safeKeep = action.keepLatestCount.coerceAtLeast(0)
                    if (allEntries.size > safeKeep) allEntries.dropLast(safeKeep) else allEntries
                }
                else -> allEntries
            }
            val reason = when (action.mode) {
                "ARCHIVE_AND_PRUNE" -> "Manual Archive & Prune (retaining newest ${action.keepLatestCount} blocks)"
                "ARCHIVE_AND_WIPE" -> "Pre-Wipe Complete Cryptographic Ledger Archive"
                else -> "Manual Full Cryptographic Ledger Archive"
            }
            val (zipBytes, zipSha) = withContext(Dispatchers.IO) {
                repository.buildCryptoLedgerArchiveZipBytes(entriesToArchive, reason)
            }
            val writeError = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = getApplication<Application>().contentResolver.openOutputStream(uri)
                        ?: error("Unable to open destination file stream")
                    stream.use { it.write(zipBytes) }
                }.exceptionOrNull()
            }
            if (writeError != null) {
                showMessage("Failed to write archive ZIP: ${writeError.message ?: "I/O error"}")
                return@launch
            }

            val label = uri.lastPathSegment?.substringAfterLast('/') ?: "ledger_archive.zip"
            when (action.mode) {
                "ARCHIVE_AND_PRUNE" -> {
                    val result = repository.archiveAndPruneCryptoLedger(
                        keepLatestCount = action.keepLatestCount,
                        archiveSha256 = zipSha,
                        archiveLabel = label,
                        accountId = _selectedAccountId.value
                    )
                    showMessage(result.summary)
                }
                "ARCHIVE_AND_WIPE" -> {
                    val result = repository.secureWipeCryptoLedger(
                        archiveSha256 = zipSha,
                        clearSecurityAuditLogs = action.clearSecurityLogs,
                        clearAiTraces = action.clearAiTraces,
                        accountId = _selectedAccountId.value
                    )
                    showMessage("Archived ZIP (${zipSha.take(12)}) · ${result.summary}")
                }
                else -> {
                    repository.appendCryptoAudit(
                        eventType = "BACKUP_EXPORT",
                        actor = "VAULT_MAINTENANCE",
                        target = label,
                        verdict = "ALLOW",
                        payloadSummary = "Exported ${entriesToArchive.size} ledger block(s) to $label (ZIP SHA-256 ${zipSha.take(16)})",
                        accountId = _selectedAccountId.value
                    )
                    showMessage("Exported ${entriesToArchive.size} ledger block(s) to ZIP (SHA-256 ${zipSha.take(12)})")
                }
            }
            _ledgerVerification.value = repository.verifyCryptoAuditLedgerIntegrity()
            _ledgerStorageMetrics.value = repository.getCryptoLedgerStorageMetrics()
        }
    }

    fun secureWipeCryptoLedgerDirect(clearSecurityAuditLogs: Boolean, clearAiTraces: Boolean) {
        viewModelScope.launch {
            val result = repository.secureWipeCryptoLedger(
                archiveSha256 = null,
                clearSecurityAuditLogs = clearSecurityAuditLogs,
                clearAiTraces = clearAiTraces,
                accountId = _selectedAccountId.value
            )
            _ledgerVerification.value = repository.verifyCryptoAuditLedgerIntegrity()
            _ledgerStorageMetrics.value = repository.getCryptoLedgerStorageMetrics()
            showMessage(result.summary)
        }
    }

    // --- Reusable Boilerplate Project Templates ---
    fun saveBoilerplateTemplate(
        existingId: Long,
        name: String,
        stackLabel: String,
        description: String,
        defaultCategory: String,
        defaultContainerProfile: String,
        defaultVibeMode: String,
        folders: List<String>,
        files: List<BoilerplateFileSpec>
    ) {
        viewModelScope.launch {
            repository.saveBoilerplateTemplate(
                accountId = _selectedAccountId.value,
                existingId = existingId,
                name = name,
                stackLabel = stackLabel,
                description = description,
                defaultCategory = defaultCategory,
                defaultContainerProfile = defaultContainerProfile,
                defaultVibeMode = defaultVibeMode,
                rawFolders = folders,
                rawFiles = files
            )
            showMessage("Saved reusable boilerplate template '${name.trim()}'")
        }
    }

    fun saveActiveProjectAsBoilerplateTemplate(name: String, stackLabel: String, description: String) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val savedId = repository.saveProjectAsBoilerplateTemplate(
                projectId = projectId,
                templateName = name,
                stackLabel = stackLabel,
                description = description
            )
            if (savedId != null) {
                showMessage("Captured active workspace as boilerplate '${name.trim()}'")
            }
        }
    }

    fun deleteBoilerplateTemplate(templateId: Long) {
        viewModelScope.launch {
            repository.deleteBoilerplateTemplate(templateId)
            showMessage("Removed custom boilerplate template")
        }
    }

    fun createProjectFromBoilerplateTemplate(
        name: String,
        description: String,
        templateId: Long,
        categoryOverride: String? = null,
        containerOverride: String? = null,
        vibeOverride: String? = null
    ) {
        viewModelScope.launch {
            val id = repository.createProjectFromBoilerplateTemplate(
                accountId = _selectedAccountId.value,
                name = name,
                description = description,
                templateId = templateId,
                categoryOverride = categoryOverride,
                containerOverride = containerOverride,
                vibeOverride = vibeOverride
            )
            if (id != null) {
                selectProject(id)
                showMessage("Scaffolded workspace '$name' from boilerplate template")
            } else {
                showMessage("Template not found")
            }
        }
    }

    // --- Sovereign On-Device Vault Login & Lock ---
    fun setupOrUpdateVaultPassphrase(operatorName: String, passphrase: String, enableLock: Boolean) {
        val trimmedPass = passphrase.trim()
        if (trimmedPass.length < 6) {
            showMessage("Vault passphrase must be at least 6 characters")
            return
        }
        viewModelScope.launch {
            val (salt, hash) = withContext(Dispatchers.Default) {
                SovereignCryptoVault.hashPassphrase(trimmedPass)
            }
            prefsRepo.saveVaultPassphrase(
                operatorName = operatorName,
                saltB64 = salt,
                hashB64 = hash,
                lockEnabled = enableLock
            )
            _isVaultUnlocked.value = true
            _vaultAuthError.value = null
            vaultFailedAttempts = 0
            repository.appendCryptoAudit(
                eventType = "AUTH_VAULT",
                actor = operatorName.trim().ifBlank { "Sovereign Commander" },
                target = "sovereign_vault_lock",
                verdict = "ALLOW",
                payloadSummary = "Configured PBKDF2-SHA256 vault passphrase (lockEnabled=$enableLock)",
                accountId = _selectedAccountId.value
            )
            showMessage(if (enableLock) "Vault Login enabled & PBKDF2 hash sealed locally" else "Vault passphrase saved locally")
        }
    }

    fun updateVaultLockPolicy(lockEnabled: Boolean, autoLockOnBackground: Boolean, deviceCredentialEnabled: Boolean) {
        viewModelScope.launch {
            val s = settings.value
            if (lockEnabled && s.vaultPassphraseHash.isBlank()) {
                showMessage("Set a Vault passphrase first before enabling Lock")
                return@launch
            }
            prefsRepo.updateVaultLockPolicy(lockEnabled, autoLockOnBackground, deviceCredentialEnabled)
            if (!lockEnabled) _isVaultUnlocked.value = true
            repository.appendCryptoAudit(
                eventType = "AUTH_VAULT",
                actor = s.vaultOperatorName,
                target = "sovereign_vault_policy",
                verdict = "ALLOW",
                payloadSummary = "Updated vault lock policy (enabled=$lockEnabled, autoLockBg=$autoLockOnBackground, deviceCred=$deviceCredentialEnabled)",
                accountId = _selectedAccountId.value
            )
            showMessage("Updated Sovereign Vault security policy")
        }
    }

    fun unlockVaultWithPassphrase(candidate: String) {
        val now = System.currentTimeMillis()
        if (now < _vaultLockoutUntilMs.value) {
            val remainingSec = ((_vaultLockoutUntilMs.value - now) / 1000L).coerceAtLeast(1L)
            _vaultAuthError.value = "Too many failed attempts. Wait ${remainingSec}s before retrying."
            return
        }
        val s = settings.value
        viewModelScope.launch {
            val valid = withContext(Dispatchers.Default) {
                SovereignCryptoVault.verifyPassphrase(candidate.trim(), s.vaultPassphraseSalt, s.vaultPassphraseHash)
            }
            if (valid) {
                vaultFailedAttempts = 0
                _vaultLockoutUntilMs.value = 0L
                _vaultAuthError.value = null
                _isVaultUnlocked.value = true
                repository.appendCryptoAudit(
                    eventType = "AUTH_VAULT",
                    actor = s.vaultOperatorName,
                    target = "vault_unlock",
                    verdict = "ALLOW",
                    payloadSummary = "Unlocked Sovereign Vault with verified PBKDF2-SHA256 passphrase",
                    accountId = _selectedAccountId.value
                )
            } else {
                vaultFailedAttempts += 1
                if (vaultFailedAttempts >= 5) {
                    _vaultLockoutUntilMs.value = System.currentTimeMillis() + 30_000L
                    vaultFailedAttempts = 0
                    _vaultAuthError.value = "5 failed attempts — Sovereign Vault locked for 30 seconds."
                } else {
                    _vaultAuthError.value = "Invalid passphrase (${5 - vaultFailedAttempts} attempt(s) remaining)."
                }
                repository.appendCryptoAudit(
                    eventType = "AUTH_VAULT",
                    actor = s.vaultOperatorName,
                    target = "vault_unlock",
                    verdict = "DENY",
                    payloadSummary = "Rejected invalid vault passphrase attempt",
                    accountId = _selectedAccountId.value
                )
            }
        }
    }

    fun unlockVaultWithDeviceCredential() {
        vaultFailedAttempts = 0
        _vaultLockoutUntilMs.value = 0L
        _vaultAuthError.value = null
        _isVaultUnlocked.value = true
        viewModelScope.launch {
            repository.appendCryptoAudit(
                eventType = "AUTH_VAULT",
                actor = settings.value.vaultOperatorName,
                target = "vault_unlock_device_cred",
                verdict = "ALLOW",
                payloadSummary = "Unlocked Sovereign Vault via Samsung device biometrics/PIN",
                accountId = _selectedAccountId.value
            )
        }
    }

    fun updateBiometricGatePolicy(gateAppEntry: Boolean, gateSensitiveSettings: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateBiometricGatePolicy(gateAppEntry, gateSensitiveSettings)
            repository.appendCryptoAudit(
                eventType = "BIOMETRIC_GATE",
                actor = settings.value.vaultOperatorName,
                target = "biometric_policy",
                verdict = "ALLOW",
                payloadSummary = "Updated Android BiometricPrompt policy (appEntry=$gateAppEntry, sensitiveSettings=$gateSensitiveSettings)",
                accountId = _selectedAccountId.value
            )
            showMessage(
                buildString {
                    append("BiometricPrompt policy saved: ")
                    append(if (gateAppEntry) "App Entry ON" else "App Entry OFF")
                    append(" · ")
                    append(if (gateSensitiveSettings) "Sensitive Settings ON" else "Sensitive Settings OFF")
                }
            )
        }
    }

    fun recordBiometricAudit(actionLabel: String, verdict: String, detail: String) {
        viewModelScope.launch {
            repository.appendCryptoAudit(
                eventType = "BIOMETRIC_GATE",
                actor = settings.value.vaultOperatorName,
                target = actionLabel.take(64),
                verdict = verdict,
                payloadSummary = detail.take(260),
                accountId = _selectedAccountId.value
            )
        }
    }

    fun unlockVaultWithBiometrics() {
        vaultFailedAttempts = 0
        _vaultLockoutUntilMs.value = 0L
        _vaultAuthError.value = null
        _isVaultUnlocked.value = true
        viewModelScope.launch {
            repository.appendCryptoAudit(
                eventType = "BIOMETRIC_GATE",
                actor = settings.value.vaultOperatorName,
                target = "app_entry_biometric_unlock",
                verdict = "ALLOW",
                payloadSummary = "Unlocked Aegis Zero-Trust Vault via Android BiometricPrompt",
                accountId = _selectedAccountId.value
            )
        }
    }

    fun lockVaultNow() {
        val s = settings.value
        val hasPassphraseGate = s.vaultLockEnabled && s.vaultPassphraseHash.isNotBlank()
        val hasBiometricGate = s.biometricGateAppEntry &&
            SovereignBiometricManager.checkAvailability(getApplication()).state.canAuthenticate
        if (!hasPassphraseGate && !hasBiometricGate) return
        _isVaultUnlocked.value = false
        _vaultAuthError.value = null
        viewModelScope.launch {
            repository.appendCryptoAudit(
                eventType = "AUTH_VAULT",
                actor = s.vaultOperatorName,
                target = "vault_lock",
                verdict = "INFO",
                payloadSummary = "Sovereign Vault session locked (biometricEntry=$hasBiometricGate, passphrase=$hasPassphraseGate)",
                accountId = _selectedAccountId.value
            )
        }
    }

    // --- Real-Time Resource Monitor, Network Egress Monitor & Opt-In GitHub Actions APK Auto-Build Prompt ---
    fun toggleResourceMonitorPaused() {
        _isResourceMonitorPaused.update { !it }
    }

    fun refreshNetworkEgressTelemetry() {
        AgentNetworkEgressMonitor.pollOsTrafficStats()
        showMessage("Polled Android kernel TrafficStats & per-agent TX counters")
    }

    fun resetNetworkEgressCounters() {
        AgentNetworkEgressMonitor.resetCounters()
        showMessage("Reset session outgoing byte counters for all autonomous agents")
    }

    fun updateEgressAlertThreshold(thresholdBytes: Long) {
        AgentNetworkEgressMonitor.setAlertThresholdBytes(thresholdBytes)
        showMessage("Updated unexpected egress alert limit to ${AgentNetworkEgressMonitor.formatBytes(thresholdBytes)}")
    }

    fun engageAirGapFromEgressMonitor() {
        setAirGapEnforced(true)
        showMessage("Master Air-Gap LOCKED — all external agent egress blocked")
    }

    fun triggerAiAutoSetup() {
        if (_isAutoSetupRunning.value) return
        viewModelScope.launch {
            runAutonomousAiSelfSetupInternal(accountId = _selectedAccountId.value, isManualTrigger = true)
        }
    }

    private suspend fun runAutonomousAiSelfSetupInternal(accountId: Long, isManualTrigger: Boolean) {
        _isAutoSetupRunning.value = true
        try {
            val s = prefsRepo.getSettingsOnce()
            val defaultAccId = repository.ensureEnterpriseSeedData()
            val targetAccId = if (accountId > 0L) accountId else defaultAccId

            // 1. Guarantee local loopback Web URL is live (strictly loopback if Air-Gap is ON)
            val safeBindLan = !s.airGapEnforced && s.webServerBindLan
            if (!webServerState.value.isRunning) {
                webServer.start(s.webServerPort, safeBindLan)
            }

            // 2. Ensure 6-hour backups & local GGUF bridge are provisioned
            TraceBackupExportManager.schedulePeriodicBackup(
                context = getApplication(),
                enabled = s.autoBackupEnabled,
                intervalHours = s.backupIntervalHours
            )
            modelBridge.scanAndSyncFolder(
                accountId = targetAccId,
                treeUriString = s.ggufFolderUri,
                folderLabel = s.ggufFolderLabel,
                currentSettings = s
            )

            // 3. Verify SHA-256 audit ledger & refresh kernel egress stats
            val ledger = repository.verifyCryptoAuditLedgerIntegrity()
            _ledgerVerification.value = ledger
            AgentNetworkEgressMonitor.pollOsTrafficStats()

            val projectsList = repository.getProjectsForAccountOnce(targetAccId)
            val agentsList = repository.getWorkforceOnce(targetAccId)
            val liveUrl = webServerState.value.loopbackUrl

            // 4. Record OMa self-setup memory & audit trail
            repository.saveOmaMemory(
                accountId = targetAccId,
                category = "SYSTEM",
                key = "Autonomous AI Auto-Setup Active",
                value = "OMa auto-configured ${projectsList.size} workspace(s), ${agentsList.count { it.enabled }} AI agent(s), On-Device Sovereign Engine, 6h local backups, and instant Web URL at $liveUrl.",
                pinned = true,
                source = "OMA_AUTO_SETUP"
            )
            repository.recordAgentStatusTransition(
                accountId = targetAccId,
                agentName = s.omaPersonaName.ifBlank { "OMa" },
                agentRole = "OPERATIONS_MANAGER",
                newStatus = "READY",
                activeTask = "Autonomous Self-Setup",
                detail = "Web URL live at $liveUrl · Ledger ${if (ledger.isIntact) "INTACT" else "CHECK"} · Zero-PC mode ready"
            )
            repository.appendCryptoAudit(
                eventType = "AUTO_SETUP",
                actor = "OMA_AI",
                target = liveUrl,
                verdict = "ALLOW",
                payloadSummary = "Autonomous AI self-setup verified workspaces, agents, backups & instant Web URL",
                accountId = targetAccId
            )
            prefsRepo.markFirstLaunchAutoSetupComplete()

            showMessage(
                if (isManualTrigger) "OMa AI Auto-Setup complete — tap Open Web App to launch $liveUrl"
                else "AI Auto-Setup ready — Web URL live at $liveUrl (no PC required)"
            )
        } finally {
            _isAutoSetupRunning.value = false
        }
    }

    private fun countActiveAutonomousWorkers(): Int {
        var count = 0
        if (_isOmaBusy.value) count += 1
        if (_isOperatorBusy.value) count += 1
        if (_isOpsBusy.value) count += 1
        if (_isScanningGgufFolder.value) count += 1
        if (_isBackupBusy.value) count += 1
        return count
    }

    fun requestPushToGitHubWithApkPrompt(ownerRepo: String, branch: String, commitMsg: String) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val project = repository.getProjectById(projectId) ?: return@launch
            val files = repository.getFilesOnce(projectId)
            val alreadyHasWorkflow = files.any { it.relativePath == AutonomousDevOpsEngine.APK_WORKFLOW_PATH }
            val priorDecision = settings.value.projectApkWorkflowChoices[projectId]

            if (!alreadyHasWorkflow && priorDecision.isNullOrBlank()) {
                _pendingApkWorkflowPrompt.value = PendingApkWorkflowPrompt(
                    projectId = projectId,
                    projectName = project.name,
                    targetRepo = ownerRepo.trim(),
                    branch = branch.trim().ifBlank { "main" },
                    commitMessage = commitMsg.trim(),
                    isPushFlow = true
                )
            } else {
                pushToGitHub(ownerRepo, branch, commitMsg)
            }
        }
    }

    fun promptApkWorkflowManuallyForActiveProject() {
        val projectId = _selectedProjectId.value ?: return
        val project = projects.value.find { it.id == projectId } ?: return
        _pendingApkWorkflowPrompt.value = PendingApkWorkflowPrompt(
            projectId = projectId,
            projectName = project.name,
            targetRepo = project.githubRepo,
            branch = project.githubBranch.ifBlank { "main" },
            isPushFlow = false
        )
    }

    fun resolveApkWorkflowPrompt(decision: String) {
        val prompt = _pendingApkWorkflowPrompt.value ?: return
        _pendingApkWorkflowPrompt.value = null
        viewModelScope.launch {
            when (decision) {
                "ADD" -> {
                    devOpsEngine.generateAndroidApkWorkflowForProject(prompt.projectId, prompt.branch)
                    prefsRepo.setProjectApkWorkflowChoice(prompt.projectId, "ENABLED")
                    repository.appendCryptoAudit(
                        eventType = "FILE_CHANGE",
                        actor = "FORGE_DEVOPS",
                        target = AutonomousDevOpsEngine.APK_WORKFLOW_PATH,
                        verdict = "ALLOW",
                        payloadSummary = "Added opt-in GitHub Actions APK auto-build workflow for '${prompt.projectName}'",
                        accountId = _selectedAccountId.value
                    )
                    showMessage("Added .github/workflows/build-android-apk.yml to '${prompt.projectName}'")
                }
                "DECLINE" -> {
                    prefsRepo.setProjectApkWorkflowChoice(prompt.projectId, "DECLINED")
                    showMessage("Skipped APK auto-build workflow for '${prompt.projectName}'")
                }
                else -> Unit
            }
            if (prompt.isPushFlow && prompt.targetRepo.isNotBlank()) {
                pushToGitHub(prompt.targetRepo, prompt.branch, prompt.commitMessage)
            }
        }
    }

    fun removeApkWorkflowFromActiveProject() {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            repository.deleteFile(projectId, AutonomousDevOpsEngine.APK_WORKFLOW_PATH, actor = "IDE_USER")
            prefsRepo.setProjectApkWorkflowChoice(projectId, "DECLINED")
            showMessage("Removed .github/workflows/build-android-apk.yml from active project")
        }
    }

    /**
     * Resets all temporary test data, logs, demo workspaces, and transient runtime metrics,
     * then immediately re-runs zero-touch production auto-setup.
     */
    fun factoryResetToCleanProductionSlate() {
        viewModelScope.launch {
            if (webServerState.value.isRunning) {
                webServer.stop("Factory reset to clean production slate")
            }
            _pendingAttachments.value = emptyList()
            _githubRepos.value = emptyList()
            _githubStatus.value = null
            _opsLiveStatus.value = null
            _latestBackupShareUri.value = null
            _editorBuffer.value = EditorBufferState()
            _diagnostics.value = emptyList()
            _previewConsole.value = emptyList()
            _terminalLogs.value = listOf(
                TerminalEntry(
                    command = "boot",
                    output = "Aegis Sovereign Sandbox Shell initialized (clean production slate). Zero-Trust Air-Gap active."
                )
            )
            designAutoSaveWriter.cancel()
            editorPrefsAutoSaveWriter.cancel()
            prefsRepo.resetToCleanProductionDefaults(preserveBackupEmail = true)
            _liveDesignDraft.value = null
            val cleanAccountId = repository.factoryResetToCleanProductionSlate()
            _isVaultUnlocked.value = true
            _vaultAuthError.value = null
            selectAccount(cleanAccountId)
            val freshSettings = prefsRepo.getSettingsOnce()
            TraceBackupExportManager.schedulePeriodicBackup(
                context = getApplication(),
                enabled = freshSettings.autoBackupEnabled,
                intervalHours = freshSettings.backupIntervalHours
            )
            modelBridge.scanAndSyncFolder(
                accountId = cleanAccountId,
                treeUriString = freshSettings.ggufFolderUri,
                folderLabel = freshSettings.ggufFolderLabel,
                currentSettings = freshSettings
            )
            _ledgerVerification.value = repository.verifyCryptoAuditLedgerIntegrity()
            _ledgerStorageMetrics.value = repository.getCryptoLedgerStorageMetrics()
            notificationManager.emit(
                accountId = cleanAccountId,
                category = "SECURITY",
                severity = "INFO",
                title = "Production Slate Reset",
                message = "Clean production environment initialized with Air-Gap active.",
                actionTarget = "OMA",
                settings = freshSettings
            )
            showMessage("Factory reset complete — clean production slate auto-configured")
        }
    }

    // --- OMa Autonomous Operations Manager & Unified Notification System ---
    fun consumeOmaPendingNavigation() {
        _omaPendingNavigation.value = null
    }

    fun sendOmaCommand(rawPrompt: String) {
        val clean = rawPrompt.trim()
        if (clean.isEmpty() || _isOmaBusy.value) return
        viewModelScope.launch {
            _isOmaBusy.value = true
            try {
                val bridge = object : OmaInternalControlBridge {
                    override suspend fun onSelectProject(projectId: Long) {
                        selectProject(projectId)
                    }

                    override suspend fun onUpdateAirGap(enabled: Boolean) {
                        prefsRepo.updateAirGap(enabled)
                        if (enabled && webServerState.value.isRunning) {
                            webServer.stop("OMa enabled Master Air-Gap lock")
                        }
                    }

                    override suspend fun onApplyThemePreset(presetName: String, design: DesignCustomization) {
                        prefsRepo.updateDesignCustomization(design)
                        _liveDesignDraft.value = null
                    }

                    override suspend fun onTriggerBackupNow(): String {
                        val outcome = traceBackupManager.exportFullTraceBundle("OMA_COMMAND_BACKUP", settings.value)
                        _latestBackupShareUri.value = outcome.shareUri
                        return outcome.summary
                    }

                    override suspend fun onToggleWebBridge(start: Boolean): String {
                        val s = settings.value
                        return if (start) {
                            if (s.airGapEnforced) {
                                "Blocked: Master Air-Gap is ON. Tell OMa 'disable air-gap and start web ide' to allow local serving."
                            } else {
                                webServer.start(s.webServerPort, s.webServerBindLan)
                                "Embedded Web IDE listening on port ${s.webServerPort}."
                            }
                        } else {
                            webServer.stop("Stopped by OMa command")
                            "Embedded Web IDE bridge stopped."
                        }
                    }

                    override suspend fun onDelegateCodeTaskToOperator(projectId: Long, prompt: String): String {
                        val result = agentEngine.executeOperatorCommand(
                            accountId = _selectedAccountId.value,
                            projectId = projectId,
                            prompt = prompt,
                            attachments = emptyList(),
                            activeFilePath = _editorBuffer.value.activeFilePath,
                            workforce = workforce.value,
                            settings = settings.value
                        )
                        rebuildPreviewBundle(repository.getFilesOnce(projectId))
                        return if (result.patches.isNotEmpty()) {
                            "Primary Operator built ${result.patches.size} file(s) inside active workspace."
                        } else {
                            "Primary Operator responded on active workspace."
                        }
                    }

                    override suspend fun onSavePlatformWide(): String {
                        val report = performPlatformWideSaveInternal(
                            triggerSource = "OMA_COMMAND",
                            sealSnapshot = true,
                            emitNotification = false
                        )
                        return report.summary
                    }
                }

                val result = omaEngine.executeCommand(
                    accountId = _selectedAccountId.value,
                    activeProjectId = _selectedProjectId.value,
                    rawPrompt = clean,
                    settings = settings.value,
                    bridge = bridge
                )
                _ledgerVerification.value = repository.verifyCryptoAuditLedgerIntegrity()
                _ledgerStorageMetrics.value = repository.getCryptoLedgerStorageMetrics()

                when (result.navigateTo) {
                    "OPERATOR" -> _omaPendingNavigation.value = IdeDestination.OPERATOR
                    "WORKSPACE" -> _omaPendingNavigation.value = IdeDestination.WORKSPACE
                    "AI_OPS" -> _omaPendingNavigation.value = IdeDestination.AI_OPS
                    "WEB_BRIDGE" -> _omaPendingNavigation.value = IdeDestination.WEB_BRIDGE
                    "ENTERPRISE" -> _omaPendingNavigation.value = IdeDestination.ENTERPRISE
                }
            } finally {
                _isOmaBusy.value = false
            }
        }
    }

    fun saveOmaMemory(
        existingId: Long = 0L,
        category: String,
        key: String,
        value: String,
        pinned: Boolean
    ) {
        if (key.isBlank() && value.isBlank()) return
        viewModelScope.launch {
            repository.saveOmaMemory(
                accountId = _selectedAccountId.value,
                existingId = existingId,
                category = category,
                key = key,
                value = value,
                pinned = pinned,
                source = "MANUAL_VAULT"
            )
            showMessage("Saved persistent memory '${key.ifBlank { "Directive" }}'")
        }
    }

    fun toggleOmaMemoryPinned(memoryId: Long, pinned: Boolean) {
        viewModelScope.launch {
            repository.toggleOmaMemoryPinned(memoryId, pinned)
        }
    }

    fun deleteOmaMemory(memoryId: Long) {
        viewModelScope.launch {
            repository.deleteOmaMemory(memoryId)
            showMessage("Removed memory entry")
        }
    }

    fun clearOmaChat() {
        viewModelScope.launch {
            repository.clearOmaChat(_selectedAccountId.value)
            showMessage("Cleared OMa conversation history")
        }
    }

    fun updateOmaSettings(
        enabled: Boolean,
        personaName: String,
        autonomyMode: String,
        systemDirective: String,
        autoMemoryExtraction: Boolean
    ) {
        viewModelScope.launch {
            prefsRepo.updateOmaSettings(
                enabled = enabled,
                personaName = personaName,
                autonomyMode = autonomyMode,
                systemDirective = systemDirective,
                autoMemoryExtraction = autoMemoryExtraction
            )
            showMessage("Updated ${personaName.ifBlank { "OMa" }} settings ($autonomyMode)")
        }
    }

    fun updateNotificationSettings(
        notificationsEnabled: Boolean,
        notifyOnOmaActions: Boolean,
        notifyOnSecurityAlerts: Boolean,
        notifyOnBackups: Boolean,
        notifyOnTaskComplete: Boolean = true,
        notifyOnCriticalErrors: Boolean = true,
        notifyOnManualInput: Boolean = true
    ) {
        viewModelScope.launch {
            prefsRepo.updateNotificationSettings(
                notificationsEnabled = notificationsEnabled,
                notifyOnOmaActions = notifyOnOmaActions,
                notifyOnSecurityAlerts = notifyOnSecurityAlerts,
                notifyOnBackups = notifyOnBackups,
                notifyOnTaskComplete = notifyOnTaskComplete,
                notifyOnCriticalErrors = notifyOnCriticalErrors,
                notifyOnManualInput = notifyOnManualInput
            )
            showMessage("Updated device notification service channels")
        }
    }

    fun refreshNotificationPermissionState() {
        _hasNotificationPermission.value = notificationManager.hasSystemNotificationPermission()
    }

    fun handleSystemNotificationRoute(navTarget: String?, alertId: Long) {
        viewModelScope.launch {
            if (alertId > 0L) {
                repository.markNotificationRead(alertId)
            }
            val dest = when (navTarget?.uppercase()) {
                "OPERATOR" -> IdeDestination.OPERATOR
                "WORKSPACE" -> IdeDestination.WORKSPACE
                "AI_OPS" -> IdeDestination.AI_OPS
                "WEB_BRIDGE" -> IdeDestination.WEB_BRIDGE
                "ENTERPRISE" -> IdeDestination.ENTERPRISE
                else -> IdeDestination.OMA
            }
            _omaPendingNavigation.value = dest
        }
    }

    fun sendTestNotification() {
        sendTestAlertByType(SovereignNotificationManager.CATEGORY_TASK_COMPLETE)
    }

    fun sendTestAlertByType(alertCategory: String) {
        viewModelScope.launch {
            val s = settings.value
            val persona = s.omaPersonaName.ifBlank { "OMa" }
            val receipt = when (alertCategory) {
                SovereignNotificationManager.CATEGORY_CRITICAL_ERROR -> {
                    notificationManager.notifyCriticalError(
                        accountId = _selectedAccountId.value,
                        agentName = persona,
                        errorTitle = "Diagnostic Error Check",
                        errorDetails = "High-priority critical error channel verified. Device banners will alert immediately on agent or ledger faults.",
                        actionTarget = "OMA",
                        settings = s
                    )
                }

                SovereignNotificationManager.CATEGORY_MANUAL_INPUT -> {
                    notificationManager.notifyManualInputRequired(
                        accountId = _selectedAccountId.value,
                        agentName = persona,
                        promptTitle = "Approval Gate Check",
                        reason = "Manual input alert channel verified. You will be alerted whenever an autonomous agent pauses for your approval.",
                        actionTarget = "AI_OPS",
                        settings = s
                    )
                }

                else -> {
                    notificationManager.notifyMajorTaskCompleted(
                        accountId = _selectedAccountId.value,
                        agentName = persona,
                        taskTitle = "Autonomous Pipeline Check",
                        summary = "Major task completion channel verified across Android system tray & local Notification Center.",
                        actionTarget = "OMA",
                        settings = s
                    )
                }
            }
            showMessage(
                if (receipt.postedToSystemTray) "Posted device alert on ${receipt.channelId}"
                else "Logged in Notification Center (grant Android notification permission for device banners)"
            )
        }
    }

    fun markNotificationRead(id: Long) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch { repository.markAllNotificationsRead() }
    }

    fun deleteNotification(id: Long) {
        viewModelScope.launch { repository.deleteNotification(id) }
    }

    fun clearAllNotifications() {
        viewModelScope.launch {
            repository.clearAllNotifications()
            showMessage("Cleared notification feed")
        }
    }

    // --- Platform-Wide Saving & Audit Log Maintenance ---
    fun savePlatformWide(triggerSource: String = "MANUAL_SAVE", sealSnapshot: Boolean = true) {
        if (_isPlatformSaving.value) return
        viewModelScope.launch {
            _isPlatformSaving.value = true
            try {
                val report = performPlatformWideSaveInternal(
                    triggerSource = triggerSource,
                    sealSnapshot = sealSnapshot,
                    emitNotification = true
                )
                showMessage("Platform saved · ${report.verifiedFileCount} file(s) & settings sealed")
            } catch (t: Throwable) {
                val errMsg = t.message ?: "storage error"
                notificationManager.notifyCriticalError(
                    accountId = _selectedAccountId.value,
                    agentName = "Platform Save Engine",
                    errorTitle = "Platform save failed",
                    errorDetails = errMsg,
                    actionTarget = "OMA",
                    settings = settings.value
                )
                showMessage("Platform save failed: $errMsg")
            } finally {
                _isPlatformSaving.value = false
            }
        }
    }

    fun autoSaveOnBackground() {
        if (_isPlatformSaving.value) return
        val buf = _editorBuffer.value
        viewModelScope.launch {
            runCatching {
                performPlatformWideSaveInternal(
                    triggerSource = "AUTO_SAVE_LIFECYCLE",
                    sealSnapshot = buf.isDirty,
                    emitNotification = false
                )
            }
        }
    }

    private suspend fun performPlatformWideSaveInternal(
        triggerSource: String,
        sealSnapshot: Boolean,
        emitNotification: Boolean
    ): PlatformSaveReport {
        val buf = _editorBuffer.value
        val activeProjectId = _selectedProjectId.value
        val report = repository.executePlatformWideSave(
            accountId = _selectedAccountId.value,
            activeProjectId = activeProjectId,
            dirtyFilePath = if (buf.isDirty) buf.activeFilePath else null,
            dirtyFileContent = if (buf.isDirty) buf.content else null,
            triggerSource = triggerSource,
            sealSnapshot = sealSnapshot
        )
        if (buf.isDirty && report.flushedDirtyFile != null) {
            _editorBuffer.update { it.copy(isDirty = false) }
            if (activeProjectId != null) {
                rebuildPreviewBundle(repository.getFilesOnce(activeProjectId))
            }
        }
        designAutoSaveWriter.cancel()
        editorPrefsAutoSaveWriter.flushNow()
        val latestEffectiveSettings = persistedSettings.value.let { base ->
            val draft = _liveDesignDraft.value
            if (draft != null) base.copy(design = draft) else base
        }
        prefsRepo.saveFullPlatformSettingsCheckpoint(
            settings = latestEffectiveSettings,
            savedAtMs = report.savedAtMs,
            saveSummary = report.summary
        )
        _liveDesignDraft.value = null
        _lastPlatformSaveReport.value = report
        _ledgerVerification.value = repository.verifyCryptoAuditLedgerIntegrity()
        _ledgerStorageMetrics.value = repository.getCryptoLedgerStorageMetrics()
        if (emitNotification) {
            notificationManager.emit(
                accountId = _selectedAccountId.value,
                category = "OMA_ACTION",
                severity = if (report.ledgerIntact) "SUCCESS" else "WARNING",
                title = "Platform State Saved",
                message = report.summary,
                actionTarget = "OMA",
                settings = settings.value
            )
        }
        return report
    }

    fun clearAgentCommandLogs() {
        viewModelScope.launch {
            repository.clearAgentCommandLogs(_selectedAccountId.value)
            showMessage("Cleared agent command audit log")
        }
    }

    fun clearAgentStatusLogs() {
        viewModelScope.launch {
            repository.clearAgentStatusLogs(_selectedAccountId.value)
            showMessage("Cleared agent status transition log")
        }
    }

    override fun onCleared() {
        super.onCleared()
        webServer.stop("App process cleared")
    }
}
