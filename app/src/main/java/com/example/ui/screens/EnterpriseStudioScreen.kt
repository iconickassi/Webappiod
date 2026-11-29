package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.BuildCircle
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AiTraceEventEntity
import com.example.data.local.BackupExportRecordEntity
import com.example.data.local.CryptoAuditLedgerEntity
import com.example.data.local.EnterpriseAccountEntity
import com.example.data.local.GitHubAccountEntity
import com.example.data.local.LocalRuntimeAssetEntity
import com.example.data.local.SecurityAuditEntity
import com.example.data.local.WorkforceAgentEntity
import com.example.data.local.WorkspaceProjectEntity
import com.example.data.local.WorkspaceSnapshotEntity
import com.example.data.preferences.LlmProviderType
import com.example.data.preferences.ReasoningEffortLevel
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.BoilerplateFileSpec
import com.example.data.repository.LedgerStorageMetrics
import com.example.data.repository.LedgerVerificationReport
import com.example.data.repository.ParsedBoilerplateTemplate
import com.example.engine.ai.DetectedGgufModel
import com.example.engine.ai.GgufScanResult
import com.example.engine.ai.ModelSwitchEvent
import com.example.engine.integrations.AutonomousDevOpsEngine
import com.example.engine.integrations.GitHubRepoSummary
import com.example.engine.security.BiometricAvailabilityReport
import com.example.engine.security.SovereignCryptoVault
import com.example.ui.components.AiEngineAndUploadPanel
import com.example.ui.components.AiTracingAndBackupsPanel
import com.example.ui.components.BoilerplateTemplatesStudioPanel
import com.example.ui.components.DesignStudioPanel
import com.example.ui.components.FactoryResetProductionDialog
import com.example.ui.components.GitHubAccountEditorDialog
import com.example.ui.components.LedgerArchivePruneDialog
import com.example.ui.components.LedgerSecureWipeDialog
import com.example.ui.components.SovereignCard
import com.example.ui.components.StatusBeaconPill
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.CustomColorPresetSlot
import com.example.ui.theme.DesignCustomization
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class EnterpriseSection(val label: String) {
    AI_ENGINE_UPLOAD("AI Engine & .gguf/.py"),
    BOILERPLATE_TEMPLATES("Templates & Stacks"),
    TRACING_BACKUPS("Thinking & 6h Backups"),
    ORG_WORKFORCE("Accounts & Agents"),
    GITHUB_DEPLOY("GitHub & Deploy"),
    DESIGN_STUDIO("Design Studio"),
    ZERO_TRUST_LLM("Zero-Trust & LLM")
}

@Composable
fun EnterpriseStudioScreen(
    accounts: List<EnterpriseAccountEntity>,
    activeAccount: EnterpriseAccountEntity?,
    projects: List<WorkspaceProjectEntity>,
    activeProject: WorkspaceProjectEntity?,
    workforce: List<WorkforceAgentEntity>,
    settings: SovereignSettings,
    snapshots: List<WorkspaceSnapshotEntity>,
    auditLogs: List<SecurityAuditEntity>,
    cryptoLedger: List<CryptoAuditLedgerEntity>,
    ledgerVerification: LedgerVerificationReport?,
    ledgerStorageMetrics: LedgerStorageMetrics,
    boilerplateTemplates: List<ParsedBoilerplateTemplate>,
    runtimeAssets: List<LocalRuntimeAssetEntity>,
    ggufScanResult: GgufScanResult?,
    detectedGgufModels: List<DetectedGgufModel>,
    activeBridgeModel: DetectedGgufModel?,
    modelSwitchHistory: List<ModelSwitchEvent>,
    isScanningGgufFolder: Boolean,
    aiTraces: List<AiTraceEventEntity>,
    backupExports: List<BackupExportRecordEntity>,
    isRuntimeBusy: Boolean,
    isBackupBusy: Boolean,
    hasShareableArchive: Boolean,
    githubAccounts: List<GitHubAccountEntity>,
    githubRepos: List<GitHubRepoSummary>,
    githubStatus: String?,
    isGithubBusy: Boolean,
    discoveredModels: List<String>,
    discoveryStatus: String?,
    onSelectAccount: (Long) -> Unit,
    onCreateAccount: (String, String, String) -> Unit,
    onDeleteAccount: (Long) -> Unit,
    onAddWorkforceAgent: (String, String, String, String, String) -> Unit,
    onUpdateWorkforceAgent: (WorkforceAgentEntity) -> Unit,
    onToggleWorkforceAgent: (WorkforceAgentEntity) -> Unit,
    onDeleteWorkforceAgent: (WorkforceAgentEntity) -> Unit,
    onPickGgufFolder: () -> Unit,
    onRescanGgufFolder: () -> Unit,
    onSelectGgufModel: (DetectedGgufModel) -> Unit,
    onToggleGgufAutoSwitch: (Boolean) -> Unit,
    onUploadLocalRuntimeFiles: () -> Unit,
    onActivateRuntimeAsset: (LocalRuntimeAssetEntity) -> Unit,
    onDeleteRuntimeAsset: (Long) -> Unit,
    onSaveHeavyAiControls: (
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
    ) -> Unit,
    onSaveBackupSchedule: (
        autoBackupEnabled: Boolean,
        intervalHours: Int,
        emailRecipient: String,
        emailRelayUrl: String,
        emailRelayToken: String,
        allowEmailRelayEgress: Boolean
    ) -> Unit,
    onPickSamsungBackupFolder: () -> Unit,
    onExportTracesNow: () -> Unit,
    onTriggerWorkManagerNow: () -> Unit,
    onShareLatestToProtonMail: () -> Unit,
    onClearAiTraces: () -> Unit,
    onSaveGitHubAccount: (GitHubAccountEntity) -> Unit,
    onDeleteGitHubAccount: (Long) -> Unit,
    onVerifyGitHubAccount: (GitHubAccountEntity) -> Unit,
    onAssignGitHubAccountToProject: (Long?) -> Unit,
    onAssignGitHubAccountForProject: (Long, Long?) -> Unit,
    onReEncryptAllTokens: () -> Unit,
    onSaveGithubConfig: (String, String, Boolean) -> Unit,
    onVerifyGithub: () -> Unit,
    onPullGithub: (String, String) -> Unit,
    onPushGithub: (String, String, String) -> Unit,
    onTriggerWebhook: (String) -> Unit,
    onSaveBoilerplateTemplate: (Long, String, String, String, String, String, String, List<String>, List<BoilerplateFileSpec>) -> Unit,
    onCaptureActiveProjectAsTemplate: (String, String, String) -> Unit,
    onDeleteBoilerplateTemplate: (Long) -> Unit,
    onLaunchProjectFromTemplate: (String, String, Long) -> Unit,
    savedDesign: DesignCustomization,
    isAutoSavingDesign: Boolean,
    onUpdateAutoSaveOnChange: (Boolean, Long) -> Unit,
    onPreviewDesign: (DesignCustomization) -> Unit,
    onSaveDesign: (DesignCustomization) -> Unit,
    onDiscardDesign: () -> Unit,
    onSaveCustomPreset: (Int, String, DesignCustomization) -> Unit,
    onApplyCustomPreset: (CustomColorPresetSlot) -> Unit,
    onClearCustomPreset: (Int) -> Unit,
    onSetAirGap: (Boolean) -> Unit,
    onSetAllowLanLlm: (Boolean) -> Unit,
    onSaveLlmConfig: (LlmProviderType, String, String, String, String) -> Unit,
    onDiscoverModels: () -> Unit,
    onUpdateEditorPrefs: (Int, Boolean, Boolean) -> Unit,
    onRestoreSnapshot: (Long) -> Unit,
    onImportFile: () -> Unit,
    onExportZip: () -> Unit,
    onClearAuditLogs: () -> Unit,
    onVerifyCryptoLedger: () -> Unit,
    onArchiveLedgerOnly: () -> Unit,
    onArchiveAndPruneLedger: (Int) -> Unit,
    onArchiveAndWipeLedger: (Boolean, Boolean) -> Unit,
    onDirectWipeLedger: (Boolean, Boolean) -> Unit,
    onSetupVaultPassphrase: (String, String, Boolean) -> Unit,
    onUpdateVaultLockPolicy: (Boolean, Boolean, Boolean) -> Unit,
    onLockVaultNow: () -> Unit,
    biometricReport: BiometricAvailabilityReport,
    hasApkWorkflowInActiveProject: Boolean,
    onUpdateBiometricGatePolicy: (Boolean, Boolean) -> Unit,
    onTestBiometricPrompt: () -> Unit,
    onPromptApkWorkflow: () -> Unit,
    onRemoveApkWorkflow: () -> Unit,
    onFactoryResetToProduction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeSection by remember { mutableStateOf(EnterpriseSection.AI_ENGINE_UPLOAD) }
    var showCreateAccountDialog by remember { mutableStateOf(false) }
    var showAddAgentDialog by remember { mutableStateOf(false) }
    var editingAgent by remember { mutableStateOf<WorkforceAgentEntity?>(null) }

    Box(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 960.dp)) {
            // Section Selector Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EnterpriseSection.entries.forEach { sec ->
                    val icon = when (sec) {
                        EnterpriseSection.AI_ENGINE_UPLOAD -> Icons.Default.Memory
                        EnterpriseSection.BOILERPLATE_TEMPLATES -> Icons.Default.CreateNewFolder
                        EnterpriseSection.TRACING_BACKUPS -> Icons.Default.Psychology
                        EnterpriseSection.ORG_WORKFORCE -> Icons.Default.Groups
                        EnterpriseSection.GITHUB_DEPLOY -> Icons.Default.Hub
                        EnterpriseSection.DESIGN_STUDIO -> Icons.Default.Palette
                        EnterpriseSection.ZERO_TRUST_LLM -> Icons.Default.Shield
                    }
                    FilterChip(
                        selected = activeSection == sec,
                        onClick = { activeSection = sec },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(sec.label, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("enterprise_tab_${sec.name}")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (activeSection) {
                    EnterpriseSection.AI_ENGINE_UPLOAD -> {
                        item {
                            AiEngineAndUploadPanel(
                                settings = settings,
                                runtimeAssets = runtimeAssets,
                                ggufScanResult = ggufScanResult,
                                detectedGgufModels = detectedGgufModels,
                                activeBridgeModel = activeBridgeModel,
                                modelSwitchHistory = modelSwitchHistory,
                                isScanningGgufFolder = isScanningGgufFolder,
                                isRuntimeBusy = isRuntimeBusy,
                                onPickGgufFolder = onPickGgufFolder,
                                onRescanGgufFolder = onRescanGgufFolder,
                                onSelectGgufModel = onSelectGgufModel,
                                onToggleGgufAutoSwitch = onToggleGgufAutoSwitch,
                                onUploadLocalRuntimeFiles = onUploadLocalRuntimeFiles,
                                onActivateRuntimeAsset = onActivateRuntimeAsset,
                                onDeleteRuntimeAsset = onDeleteRuntimeAsset,
                                onSaveHeavyAiControls = onSaveHeavyAiControls
                            )
                        }
                    }

                    EnterpriseSection.BOILERPLATE_TEMPLATES -> {
                        item {
                            BoilerplateTemplatesStudioPanel(
                                activeProject = activeProject,
                                templates = boilerplateTemplates,
                                onSaveTemplate = onSaveBoilerplateTemplate,
                                onCaptureActiveProjectAsTemplate = onCaptureActiveProjectAsTemplate,
                                onDeleteTemplate = onDeleteBoilerplateTemplate,
                                onLaunchProjectFromTemplate = onLaunchProjectFromTemplate
                            )
                        }
                    }

                    EnterpriseSection.TRACING_BACKUPS -> {
                        item {
                            AiTracingAndBackupsPanel(
                                settings = settings,
                                traces = aiTraces,
                                backupExports = backupExports,
                                isBackupBusy = isBackupBusy,
                                hasShareableArchive = hasShareableArchive,
                                onSaveBackupSchedule = onSaveBackupSchedule,
                                onPickSamsungBackupFolder = onPickSamsungBackupFolder,
                                onExportTracesNow = onExportTracesNow,
                                onTriggerWorkManagerNow = onTriggerWorkManagerNow,
                                onShareLatestToProtonMail = onShareLatestToProtonMail,
                                onClearAiTraces = onClearAiTraces
                            )
                        }
                    }

                    EnterpriseSection.ORG_WORKFORCE -> {
                        item {
                            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.Business, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text("Isolated Enterprise Accounts (${accounts.size})", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Button(
                                        onClick = { showCreateAccountDialog = true },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("create_account_button")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("New Account", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Each account maintains strictly isolated projects, workforce agents, Operator chat threads, and sandbox storage.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    accounts.forEach { acc ->
                                        val isActive = acc.id == activeAccount?.id
                                        Surface(
                                            onClick = { onSelectAccount(acc.id) },
                                            shape = MaterialTheme.shapes.medium,
                                            color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
                                            border = BorderStroke(
                                                if (isActive) 2.dp else 1.dp,
                                                if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(acc.orgName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                    Text(
                                                        "${acc.tierLabel} · ${acc.isolationNamespace}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (isActive) {
                                                    StatusBeaconPill("ACTIVE", MaterialTheme.colorScheme.primary)
                                                } else if (accounts.size > 1) {
                                                    IconButton(onClick = { onDeleteAccount(acc.id) }) {
                                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete account", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                        Text("AI Agent Workforce (${workforce.size})", style = MaterialTheme.typography.titleMedium)
                                    }
                                    OutlinedButton(
                                        onClick = { showAddAgentDialog = true },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("add_workforce_agent_button")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Add Specialist", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    workforce.forEach { agent ->
                                        val tint = DesignCustomization.parseHexColor(agent.accentHex, MaterialTheme.colorScheme.primary)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(MaterialTheme.shapes.medium)
                                                .background(MaterialTheme.colorScheme.background)
                                                .border(1.dp, tint.copy(alpha = 0.4f), MaterialTheme.shapes.medium)
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Text(agent.name, style = MaterialTheme.typography.titleSmall, color = tint)
                                                    Text(agent.role, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Text(
                                                    agent.directive,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(onClick = { editingAgent = agent }) {
                                                    Icon(
                                                        Icons.Default.Edit,
                                                        contentDescription = "Edit agent system prompt",
                                                        tint = MaterialTheme.colorScheme.secondary
                                                    )
                                                }
                                                if (agent.role != "PRIMARY_OPERATOR") {
                                                    Switch(
                                                        checked = agent.enabled,
                                                        onCheckedChange = { onToggleWorkforceAgent(agent) }
                                                    )
                                                    IconButton(onClick = { onDeleteWorkforceAgent(agent) }) {
                                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove agent", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                } else {
                                                    StatusBeaconPill("PRIMARY", MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    EnterpriseSection.GITHUB_DEPLOY -> {
                        item {
                            GitHubAndDeploySection(
                                enterpriseAccountId = activeAccount?.id ?: 1L,
                                projects = projects,
                                activeProject = activeProject,
                                settings = settings,
                                githubAccounts = githubAccounts,
                                githubRepos = githubRepos,
                                githubStatus = githubStatus,
                                isGithubBusy = isGithubBusy,
                                onSaveGitHubAccount = onSaveGitHubAccount,
                                onDeleteGitHubAccount = onDeleteGitHubAccount,
                                onVerifyGitHubAccount = onVerifyGitHubAccount,
                                onAssignGitHubAccountToProject = onAssignGitHubAccountToProject,
                                onAssignGitHubAccountForProject = onAssignGitHubAccountForProject,
                                onReEncryptAllTokens = onReEncryptAllTokens,
                                onPullGithub = onPullGithub,
                                onPushGithub = onPushGithub,
                                hasApkWorkflowInActiveProject = hasApkWorkflowInActiveProject,
                                onPromptApkWorkflow = onPromptApkWorkflow,
                                onRemoveApkWorkflow = onRemoveApkWorkflow,
                                onTriggerWebhook = onTriggerWebhook,
                                onImportFile = onImportFile,
                                onExportZip = onExportZip
                            )
                        }
                    }

                    EnterpriseSection.DESIGN_STUDIO -> {
                        item {
                            DesignStudioPanel(
                                savedDesign = savedDesign,
                                liveDesign = settings.design,
                                customPresets = settings.customColorPresets,
                                autoSaveOnChange = settings.autoSaveOnChange,
                                autoSaveDebounceMs = settings.autoSaveDebounceMs,
                                isAutoSaving = isAutoSavingDesign,
                                onUpdateAutoSaveOnChange = onUpdateAutoSaveOnChange,
                                onPreviewDesign = onPreviewDesign,
                                onSaveDesign = onSaveDesign,
                                onDiscardDesign = onDiscardDesign,
                                onSaveCustomPreset = onSaveCustomPreset,
                                onApplyCustomPreset = onApplyCustomPreset,
                                onClearCustomPreset = onClearCustomPreset
                            )
                        }
                    }

                    EnterpriseSection.ZERO_TRUST_LLM -> {
                        item {
                            ZeroTrustAndLlmSection(
                                settings = settings,
                                snapshots = snapshots,
                                auditLogs = auditLogs,
                                cryptoLedger = cryptoLedger,
                                ledgerVerification = ledgerVerification,
                                ledgerStorageMetrics = ledgerStorageMetrics,
                                discoveredModels = discoveredModels,
                                discoveryStatus = discoveryStatus,
                                onSetAirGap = onSetAirGap,
                                onSetAllowLanLlm = onSetAllowLanLlm,
                                onSaveLlmConfig = onSaveLlmConfig,
                                onDiscoverModels = onDiscoverModels,
                                onUpdateEditorPrefs = onUpdateEditorPrefs,
                                onUpdateAutoSaveOnChange = onUpdateAutoSaveOnChange,
                                onRestoreSnapshot = onRestoreSnapshot,
                                onClearAuditLogs = onClearAuditLogs,
                                onVerifyCryptoLedger = onVerifyCryptoLedger,
                                onArchiveLedgerOnly = onArchiveLedgerOnly,
                                onArchiveAndPruneLedger = onArchiveAndPruneLedger,
                                onArchiveAndWipeLedger = onArchiveAndWipeLedger,
                                onDirectWipeLedger = onDirectWipeLedger,
                                onSetupVaultPassphrase = onSetupVaultPassphrase,
                                onUpdateVaultLockPolicy = onUpdateVaultLockPolicy,
                                onLockVaultNow = onLockVaultNow,
                                biometricReport = biometricReport,
                                onUpdateBiometricGatePolicy = onUpdateBiometricGatePolicy,
                                onTestBiometricPrompt = onTestBiometricPrompt,
                                onFactoryResetToProduction = onFactoryResetToProduction
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateAccountDialog) {
        CreateEnterpriseAccountDialog(
            onDismiss = { showCreateAccountDialog = false },
            onCreate = onCreateAccount
        )
    }
    if (showAddAgentDialog) {
        AddWorkforceAgentDialog(
            onDismiss = { showAddAgentDialog = false },
            onAdd = onAddWorkforceAgent
        )
    }
    editingAgent?.let { target ->
        EditWorkforceAgentDialog(
            agent = target,
            onDismiss = { editingAgent = null },
            onSave = { updated ->
                onUpdateWorkforceAgent(updated)
                editingAgent = null
            }
        )
    }
}

@Composable
private fun GitHubAndDeploySection(
    enterpriseAccountId: Long,
    projects: List<WorkspaceProjectEntity>,
    activeProject: WorkspaceProjectEntity?,
    settings: SovereignSettings,
    githubAccounts: List<GitHubAccountEntity>,
    githubRepos: List<GitHubRepoSummary>,
    githubStatus: String?,
    isGithubBusy: Boolean,
    onSaveGitHubAccount: (GitHubAccountEntity) -> Unit,
    onDeleteGitHubAccount: (Long) -> Unit,
    onVerifyGitHubAccount: (GitHubAccountEntity) -> Unit,
    onAssignGitHubAccountToProject: (Long?) -> Unit,
    onAssignGitHubAccountForProject: (Long, Long?) -> Unit,
    onReEncryptAllTokens: () -> Unit,
    onPullGithub: (String, String) -> Unit,
    onPushGithub: (String, String, String) -> Unit,
    hasApkWorkflowInActiveProject: Boolean,
    onPromptApkWorkflow: () -> Unit,
    onRemoveApkWorkflow: () -> Unit,
    onTriggerWebhook: (String) -> Unit,
    onImportFile: () -> Unit,
    onExportZip: () -> Unit
) {
    var showGitHubDialog by remember { mutableStateOf(false) }
    var editingGitHubAccount by remember { mutableStateOf<GitHubAccountEntity?>(null) }
    var providerFilter by remember { mutableStateOf("ALL") }
    var repoSlug by remember(activeProject?.githubRepo) { mutableStateOf(activeProject?.githubRepo.orEmpty()) }
    var branch by remember(activeProject?.githubBranch) { mutableStateOf(activeProject?.githubBranch?.ifBlank { "main" } ?: "main") }
    var commitMsg by remember { mutableStateOf("Aegis Operator commit from Samsung mobile IDE") }
    var webhookUrl by remember(settings.webhookDeployUrl) { mutableStateOf(settings.webhookDeployUrl) }

    val assignedAccount = githubAccounts.find { it.id == activeProject?.assignedGithubAccountId }
    val sealedCount = remember(githubAccounts) {
        githubAccounts.count { SovereignCryptoVault.isEncrypted(it.personalAccessToken) }
    }
    val filteredAccounts = remember(githubAccounts, providerFilter) {
        if (providerFilter == "ALL") githubAccounts else githubAccounts.filter { it.providerType.equals(providerFilter, ignoreCase = true) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Multi-Account GitHub Vault
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Multi-Provider Encrypted Git Vault (${githubAccounts.size})", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (settings.airGapEnforced) "Master Air-Gap is ON — all outbound Git traffic is hard-blocked."
                            else "GitHub, GitLab, Gitea, Forgejo, Bitbucket & custom Git tokens encrypted with Android Keystore AES-256-GCM.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = {
                        editingGitHubAccount = null
                        showGitHubDialog = true
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("add_github_account_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Add Account", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Hardware Keystore Token Encryption Status Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = SovereignEmerald, modifier = Modifier.size(16.dp))
                    Text(
                        "Hardware Keystore Vault: $sealedCount/${githubAccounts.size} Git PAT(s) AES-256-GCM sealed",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                OutlinedButton(
                    onClick = onReEncryptAllTokens,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("reseal_git_tokens_button")
                ) {
                    Text("Verify / Re-Seal", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (githubAccounts.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("ALL", "GITHUB", "GITLAB", "GITEA", "FORGEJO", "BITBUCKET", "CUSTOM_GIT").forEach { provider ->
                        FilterChip(
                            selected = providerFilter == provider,
                            onClick = { providerFilter = provider },
                            label = { Text(provider.replace('_', ' '), style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("git_provider_filter_$provider")
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (githubAccounts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                        .padding(12.dp)
                ) {
                    Text(
                        "0 Git provider accounts connected (Zero-Trust clean slate). Tap 'Add Account' to store encrypted tokens for GitHub, GitLab, Gitea, Forgejo, Bitbucket, or custom Git hosts with per-account egress locks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (filteredAccounts.isEmpty()) {
                Text(
                    "No accounts match the $providerFilter filter.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredAccounts.forEach { acc ->
                        val isAssignedToActive = activeProject?.assignedGithubAccountId == acc.id
                        val statusColor = when {
                            !acc.allowEgress -> AmberSignal
                            acc.lastStatus == "VERIFIED" -> SovereignEmerald
                            acc.lastStatus == "ERROR" -> CrimsonLock
                            else -> ElectricCyan
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.background)
                                .border(
                                    width = if (isAssignedToActive) 2.dp else 1.dp,
                                    color = if (isAssignedToActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = MaterialTheme.shapes.medium
                                )
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(acc.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        StatusBeaconPill(acc.providerType, ElectricCyan)
                                        if (isAssignedToActive) {
                                            StatusBeaconPill("PROJECT ACTIVE", MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    val handle = acc.verifiedLogin.ifBlank { acc.username }
                                    val tokenBadge = SovereignCryptoVault.tokenProtectionBadge(acc.personalAccessToken)
                                    Text(
                                        buildString {
                                            append(if (handle.isNotBlank()) "@$handle" else "Unverified identity")
                                            if (acc.defaultOwner.isNotBlank()) append(" · owner: ${acc.defaultOwner}")
                                            append(" · $tokenBadge")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        acc.apiBaseUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan.copy(alpha = 0.85f),
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                                StatusBeaconPill(
                                    if (!acc.allowEgress) "EGRESS LOCKED" else acc.lastStatus,
                                    statusColor
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Authorize TLS Egress", style = MaterialTheme.typography.bodySmall)
                                Switch(
                                    checked = acc.allowEgress,
                                    onCheckedChange = { onSaveGitHubAccount(acc.copy(allowEgress = it)) },
                                    modifier = Modifier.testTag("github_account_egress_${acc.id}")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { onVerifyGitHubAccount(acc) },
                                        enabled = !isGithubBusy,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("verify_github_account_${acc.id}")
                                    ) {
                                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Verify & Repos", style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (!isAssignedToActive && activeProject != null) {
                                        Button(
                                            onClick = { onAssignGitHubAccountToProject(acc.id) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("assign_github_account_${acc.id}")
                                        ) {
                                            Text("Use for Project", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                Row {
                                    IconButton(onClick = {
                                        editingGitHubAccount = acc
                                        showGitHubDialog = true
                                    }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit GitHub account")
                                    }
                                    IconButton(onClick = { onDeleteGitHubAccount(acc.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete GitHub account")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            githubStatus?.let { st ->
                Spacer(Modifier.height(8.dp))
                Text(
                    st,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (st.startsWith("ZERO-TRUST") || st.contains("failed", true)) CrimsonLock else MaterialTheme.colorScheme.primary
                )
            }
        }

        // Dedicated Project Assignment + Repository Sync
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Project GitHub Binding: ${activeProject?.name ?: "No Project"}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Operator & AI DevOps agents strictly use ONLY the GitHub account assigned below (or explicitly named in chat) — zero cross-project token leakage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBeaconPill(
                    assignedAccount?.label ?: "LOCAL ONLY",
                    if (assignedAccount != null) SovereignEmerald else AmberSignal
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = activeProject?.assignedGithubAccountId == null,
                    onClick = { onAssignGitHubAccountToProject(null) },
                    label = { Text("Local Only (None)", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("project_github_local_only_chip")
                )
                githubAccounts.forEach { acc ->
                    FilterChip(
                        selected = activeProject?.assignedGithubAccountId == acc.id,
                        onClick = { onAssignGitHubAccountToProject(acc.id) },
                        label = {
                            val suffix = acc.verifiedLogin.ifBlank { acc.username }.let { if (it.isNotBlank()) " (@$it)" else "" }
                            Text("${acc.label}$suffix", style = MaterialTheme.typography.labelSmall)
                        },
                        modifier = Modifier.testTag("project_github_chip_${acc.id}")
                    )
                }
            }

            if (githubRepos.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("Loaded Repositories (tap to target)", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    githubRepos.forEach { repo ->
                        FilterChip(
                            selected = repoSlug == repo.fullName,
                            onClick = {
                                repoSlug = repo.fullName
                                branch = repo.defaultBranch
                            },
                            label = { Text(repo.fullName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = repoSlug,
                onValueChange = { repoSlug = it },
                label = { Text("Target Repo (owner/repo)") },
                placeholder = { Text("e.g. ${assignedAccount?.defaultOwner?.ifBlank { "octocat" } ?: "octocat"}/my-project") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("github_repo_input")
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = branch,
                    onValueChange = { branch = it },
                    label = { Text("Branch") },
                    singleLine = true,
                    modifier = Modifier.weight(0.4f)
                )
                OutlinedTextField(
                    value = commitMsg,
                    onValueChange = { commitMsg = it },
                    label = { Text("Commit Message") },
                    singleLine = true,
                    modifier = Modifier.weight(0.6f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onPullGithub(repoSlug, branch) },
                    enabled = repoSlug.isNotBlank() && !isGithubBusy,
                    modifier = Modifier.weight(1f).testTag("github_pull_button")
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Pull Repo")
                }
                Button(
                    onClick = { onPushGithub(repoSlug, branch, commitMsg) },
                    enabled = repoSlug.isNotBlank() && !isGithubBusy,
                    modifier = Modifier.weight(1f).testTag("github_push_button")
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Commit & Push")
                }
            }
            Spacer(Modifier.height(10.dp))
            val projectApkChoice = activeProject?.id?.let { settings.projectApkWorkflowChoices[it] }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BuildCircle,
                        contentDescription = null,
                        tint = if (hasApkWorkflowInActiveProject) SovereignEmerald else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "GitHub Actions APK Auto-Build (Opt-In)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when {
                                hasApkWorkflowInActiveProject -> "Active: ${AutonomousDevOpsEngine.APK_WORKFLOW_PATH} builds a ready-to-install phone APK on every push."
                                projectApkChoice == "DECLINED" -> "Opted out for this project. Tap Configure to enable later."
                                else -> "Automatically asks on push whether to add an Android APK build workflow."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.size(8.dp))
                if (hasApkWorkflowInActiveProject) {
                    OutlinedButton(
                        onClick = onRemoveApkWorkflow,
                        modifier = Modifier.testTag("remove_apk_workflow_button")
                    ) {
                        Text("Remove")
                    }
                } else {
                    OutlinedButton(
                        onClick = onPromptApkWorkflow,
                        enabled = activeProject != null,
                        modifier = Modifier.testTag("configure_apk_workflow_button")
                    ) {
                        Text("Configure")
                    }
                }
            }
        }

        // Per-Project Git Credential Routing Matrix
        if (projects.isNotEmpty()) {
            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                Text("Per-Project Agent Git Credential Matrix (${projects.size})", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Assign each workspace its dedicated encrypted Git account. When you switch projects, Autonomous Agent & DevOps services automatically load only that project's bound credentials.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    projects.forEach { proj ->
                        val projGit = githubAccounts.find { it.id == proj.assignedGithubAccountId }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.background)
                                .border(
                                    width = if (proj.id == activeProject?.id) 1.5.dp else 1.dp,
                                    color = if (proj.id == activeProject?.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = MaterialTheme.shapes.small
                                )
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(proj.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${proj.category} · ${proj.containerProfile}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBeaconPill(
                                    label = projGit?.let { "${it.providerType}: ${it.label}" } ?: "LOCAL ONLY",
                                    accentColor = if (projGit != null) SovereignEmerald else AmberSignal
                                )
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = proj.assignedGithubAccountId == null,
                                    onClick = { onAssignGitHubAccountForProject(proj.id, null) },
                                    label = { Text("Local Only", style = MaterialTheme.typography.labelSmall) }
                                )
                                githubAccounts.forEach { acc ->
                                    FilterChip(
                                        selected = proj.assignedGithubAccountId == acc.id,
                                        onClick = { onAssignGitHubAccountForProject(proj.id, acc.id) },
                                        label = { Text("${acc.label} (${acc.providerType})", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Deploy Webhooks & Desktop Handoff Portability
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text("Deploy Webhooks & Desktop Handoff", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = webhookUrl,
                onValueChange = { webhookUrl = it },
                label = { Text("HTTPS Deploy Hook (Self-Hosted CI / Custom Endpoint)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onTriggerWebhook(webhookUrl) },
                enabled = webhookUrl.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Trigger HTTPS Deploy Hook")
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onImportFile, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Import File")
                }
                Button(onClick = onExportZip, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Export ZIP")
                }
            }
        }
    }

    if (showGitHubDialog) {
        GitHubAccountEditorDialog(
            enterpriseAccountId = enterpriseAccountId,
            existing = editingGitHubAccount,
            onDismiss = { showGitHubDialog = false },
            onSave = onSaveGitHubAccount
        )
    }
}

@Composable
private fun ZeroTrustAndLlmSection(
    settings: SovereignSettings,
    snapshots: List<WorkspaceSnapshotEntity>,
    auditLogs: List<SecurityAuditEntity>,
    cryptoLedger: List<CryptoAuditLedgerEntity>,
    ledgerVerification: LedgerVerificationReport?,
    ledgerStorageMetrics: LedgerStorageMetrics,
    discoveredModels: List<String>,
    discoveryStatus: String?,
    onSetAirGap: (Boolean) -> Unit,
    onSetAllowLanLlm: (Boolean) -> Unit,
    onSaveLlmConfig: (LlmProviderType, String, String, String, String) -> Unit,
    onDiscoverModels: () -> Unit,
    onUpdateEditorPrefs: (Int, Boolean, Boolean) -> Unit,
    onUpdateAutoSaveOnChange: (Boolean, Long) -> Unit,
    onRestoreSnapshot: (Long) -> Unit,
    onClearAuditLogs: () -> Unit,
    onVerifyCryptoLedger: () -> Unit,
    onArchiveLedgerOnly: () -> Unit,
    onArchiveAndPruneLedger: (Int) -> Unit,
    onArchiveAndWipeLedger: (Boolean, Boolean) -> Unit,
    onDirectWipeLedger: (Boolean, Boolean) -> Unit,
    onSetupVaultPassphrase: (String, String, Boolean) -> Unit,
    onUpdateVaultLockPolicy: (Boolean, Boolean, Boolean) -> Unit,
    onLockVaultNow: () -> Unit,
    biometricReport: BiometricAvailabilityReport,
    onUpdateBiometricGatePolicy: (Boolean, Boolean) -> Unit,
    onTestBiometricPrompt: () -> Unit,
    onFactoryResetToProduction: () -> Unit
) {
    var selectedProvider by remember(settings.llmProvider) { mutableStateOf(settings.llmProvider) }
    var endpointUrl by remember(settings.llmEndpointUrl) { mutableStateOf(settings.llmEndpointUrl) }
    var modelName by remember(settings.llmModelName) { mutableStateOf(settings.llmModelName) }
    var bearerToken by remember(settings.llmBearerToken) { mutableStateOf(settings.llmBearerToken) }
    var allowlist by remember(settings.hostAllowlist) { mutableStateOf(settings.hostAllowlist) }
    var fontSlider by remember(settings.editorFontSizeSp) { mutableFloatStateOf(settings.editorFontSizeSp.toFloat()) }
    var vaultOperatorName by remember(settings.vaultOperatorName) { mutableStateOf(settings.vaultOperatorName) }
    var vaultPass1 by remember { mutableStateOf("") }
    var vaultPass2 by remember { mutableStateOf("") }
    var ledgerFilter by remember { mutableStateOf("ALL") }
    var showArchivePruneDialog by remember { mutableStateOf(false) }
    var showSecureWipeDialog by remember { mutableStateOf(false) }
    var showFactoryResetDialog by remember { mutableStateOf(false) }
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Production Launch Readiness & Clean Factory Reset Card
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = SovereignEmerald)
                    Column {
                        Text("Production Auto-Setup & Launch Status", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Zero-touch first-launch provisioning is active. All temporary test metrics and pre-seeded third-party integrations are disabled.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusBeaconPill(
                    label = if (settings.firstLaunchAutoSetupComplete) "LAUNCH READY" else "INITIALIZING",
                    accentColor = SovereignEmerald
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBeaconPill("AUTO-SETUP OK", SovereignEmerald)
                StatusBeaconPill(
                    if (settings.airGapEnforced) "AIR-GAP LOCKED" else "EGRESS CUSTOM",
                    if (settings.airGapEnforced) SovereignEmerald else AmberSignal
                )
                StatusBeaconPill(
                    if (settings.autoBackupEnabled) "${settings.backupIntervalHours}H BACKUP ON" else "BACKUP PAUSED",
                    if (settings.autoBackupEnabled) ElectricCyan else AmberSignal
                )
                StatusBeaconPill("0 TEST CONNECTORS", SovereignEmerald)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { showFactoryResetDialog = true },
                modifier = Modifier.fillMaxWidth().testTag("factory_reset_production_button")
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, tint = CrimsonLock, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Reset Test Data to Clean Production Slate", color = CrimsonLock)
            }
        }
        // Sovereign Vault Login & Passphrase Protection
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Sovereign Vault Login & Lock", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Local PBKDF2-SHA256 passphrase + Samsung biometrics/PIN lock with 0 cloud accounts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusBeaconPill(
                    label = if (settings.vaultLockEnabled) "LOCKED GATE ON" else "UNLOCKED",
                    accentColor = if (settings.vaultLockEnabled) SovereignEmerald else AmberSignal
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = vaultOperatorName,
                onValueChange = { vaultOperatorName = it },
                label = { Text("Commander / Operator Identity") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("vault_operator_name_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = vaultPass1,
                onValueChange = { vaultPass1 = it },
                label = {
                    Text(
                        if (settings.vaultPassphraseHash.isNotBlank()) "New Vault Passphrase (min 6 chars)"
                        else "Create Vault Passphrase (min 6 chars)"
                    )
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("vault_setup_pass1_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = vaultPass2,
                onValueChange = { vaultPass2 = it },
                label = { Text("Confirm Vault Passphrase") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("vault_setup_pass2_input")
            )
            if (vaultPass2.isNotEmpty() && vaultPass1 != vaultPass2) {
                Spacer(Modifier.height(4.dp))
                Text("Passphrases do not match", style = MaterialTheme.typography.labelSmall, color = CrimsonLock)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onSetupVaultPassphrase(vaultOperatorName, vaultPass1, true)
                        vaultPass1 = ""
                        vaultPass2 = ""
                    },
                    enabled = vaultPass1.length >= 6 && vaultPass1 == vaultPass2,
                    modifier = Modifier.weight(1f).testTag("save_vault_passphrase_button")
                ) {
                    Text("Seal Passphrase & Enable Lock")
                }
                val canLockVaultNow = (settings.vaultLockEnabled && settings.vaultPassphraseHash.isNotBlank()) ||
                    (settings.biometricGateAppEntry && biometricReport.state.canAuthenticate)
                if (canLockVaultNow) {
                    OutlinedButton(
                        onClick = onLockVaultNow,
                        modifier = Modifier.testTag("lock_vault_now_settings_button")
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Lock Now")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            // Zero-Trust Android BiometricPrompt Layer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.background)
                    .border(
                        1.dp,
                        if (biometricReport.state.canAuthenticate) SovereignEmerald.copy(alpha = 0.55f) else AmberSignal.copy(alpha = 0.55f),
                        MaterialTheme.shapes.small
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = "Biometric authentication",
                            tint = if (biometricReport.state.canAuthenticate) SovereignEmerald else AmberSignal,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Zero-Trust BiometricPrompt Layer",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = biometricReport.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusBeaconPill(
                        label = biometricReport.state.label,
                        accentColor = if (biometricReport.state.canAuthenticate) SovereignEmerald else AmberSignal
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Biometric App Entry Lock (BiometricPrompt)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(
                            "Require Samsung fingerprint, face, or device PIN when launching or resuming the app.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.biometricGateAppEntry,
                        enabled = biometricReport.state.canAuthenticate,
                        onCheckedChange = {
                            onUpdateBiometricGatePolicy(it, settings.biometricGateSensitiveSettings)
                        },
                        modifier = Modifier.testTag("biometric_app_entry_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Require Biometrics for Sensitive Settings", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(
                            "Protects Air-Gap disable, Git credentials, ledger wipes, vault policy changes & factory resets.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.biometricGateSensitiveSettings,
                        enabled = biometricReport.state.canAuthenticate,
                        onCheckedChange = {
                            onUpdateBiometricGatePolicy(settings.biometricGateAppEntry, it)
                        },
                        modifier = Modifier.testTag("biometric_sensitive_settings_switch")
                    )
                }
                OutlinedButton(
                    onClick = onTestBiometricPrompt,
                    enabled = biometricReport.state.canAuthenticate,
                    modifier = Modifier.fillMaxWidth().testTag("test_biometric_prompt_button")
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Verify BiometricPrompt Now")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Require Passphrase Login on App Launch", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = settings.vaultLockEnabled,
                    onCheckedChange = {
                        onUpdateVaultLockPolicy(it, settings.vaultAutoLockOnBackground, settings.vaultDeviceCredentialEnabled)
                    },
                    modifier = Modifier.testTag("vault_lock_enabled_switch")
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-Lock When App Moves to Background", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = settings.vaultAutoLockOnBackground,
                    onCheckedChange = {
                        onUpdateVaultLockPolicy(settings.vaultLockEnabled, it, settings.vaultDeviceCredentialEnabled)
                    }
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Allow Biometric Fallback on Passphrase Lock", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = settings.vaultDeviceCredentialEnabled,
                    onCheckedChange = {
                        onUpdateVaultLockPolicy(settings.vaultLockEnabled, settings.vaultAutoLockOnBackground, it)
                    }
                )
            }
        }

        // Air-Gap Switch
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Master Air-Gap Egress Lock", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Blocks 100% of outbound traffic (GitHub, LAN LLM, webhooks) for strict offline sovereignty.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = settings.airGapEnforced, onCheckedChange = onSetAirGap, modifier = Modifier.testTag("air_gap_master_switch"))
            }
        }

        // Local LLM Bridge
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Text("Sovereign AI Engine & Local LLM Runtime", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LlmProviderType.entries.forEach { p ->
                    FilterChip(
                        selected = selectedProvider == p,
                        onClick = { selectedProvider = p },
                        label = { Text(p.displayName, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(selectedProvider.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (selectedProvider != LlmProviderType.ON_DEVICE_AUTONOMOUS) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = endpointUrl, onValueChange = { endpointUrl = it }, label = { Text("Local Endpoint URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = modelName, onValueChange = { modelName = it }, label = { Text("Model Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = allowlist, onValueChange = { allowlist = it }, label = { Text("Host Allowlist (CSV)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = bearerToken, onValueChange = { bearerToken = it }, label = { Text("Optional Bearer Token") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Allow Private LAN IPs (192.168.x / 10.x)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = settings.allowLanLlm, onCheckedChange = onSetAllowLanLlm)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSaveLlmConfig(selectedProvider, endpointUrl, modelName, bearerToken, allowlist) }) { Text("Save Policy") }
                if (selectedProvider != LlmProviderType.ON_DEVICE_AUTONOMOUS) {
                    OutlinedButton(onClick = {
                        onSaveLlmConfig(selectedProvider, endpointUrl, modelName, bearerToken, allowlist)
                        onDiscoverModels()
                    }) {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.size(5.dp))
                        Text("Probe Models")
                    }
                }
            }
            discoveryStatus?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
            }
            if (discoveredModels.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    discoveredModels.forEach { m ->
                        FilterChip(selected = modelName == m, onClick = { modelName = m }, label = { Text(m, style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        }

        // Editor & Auto-Apply Controls
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Text("IDE & Operator Automation", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("Code Font Size: ${fontSlider.toInt()}sp", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = fontSlider,
                onValueChange = { fontSlider = it },
                onValueChangeFinished = { onUpdateEditorPrefs(fontSlider.toInt(), settings.wordWrap, settings.autoApplyAgentPatches) },
                valueRange = 10f..20f
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Operator Auto-Code (Apply automatically)", style = MaterialTheme.typography.bodySmall)
                Switch(checked = settings.autoApplyAgentPatches, onCheckedChange = { onUpdateEditorPrefs(fontSlider.toInt(), settings.wordWrap, it) })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Code Editor Soft Word Wrap", style = MaterialTheme.typography.bodySmall)
                Switch(checked = settings.wordWrap, onCheckedChange = { onUpdateEditorPrefs(fontSlider.toInt(), it, settings.autoApplyAgentPatches) })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-save on change (Debounced DataStore)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Coalesces rapid setting edits (${settings.autoSaveDebounceMs}ms delay) to save battery & flash I/O.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.autoSaveOnChange,
                    onCheckedChange = { onUpdateAutoSaveOnChange(it, settings.autoSaveDebounceMs) },
                    modifier = Modifier.testTag("settings_auto_save_on_change_switch")
                )
            }
        }

        // Local SHA-256 Snapshots
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.History, contentDescription = null, tint = AmberSignal)
                Text("Local SHA-256 Snapshots (${snapshots.size})", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            snapshots.take(6).forEach { snap ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(snap.message, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text("${snap.commitHash} · ${snap.fileCount} files", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { onRestoreSnapshot(snap.id) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Restore", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Append-Only Cryptographic Audit Ledger (SHA-256 Hash Chain)
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cryptographic Audit Ledger (${cryptoLedger.size})", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Append-only local Room SHA-256 hash chain recording agent actions, file diffs, model calls, Git credentials & exports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val isIntact = ledgerVerification?.isIntact != false
                StatusBeaconPill(
                    label = if (isIntact) "CHAIN INTACT" else "TAMPER ALERT",
                    accentColor = if (isIntact) SovereignEmerald else CrimsonLock
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Head: ${(ledgerVerification?.headHash ?: cryptoLedger.firstOrNull()?.entryHash ?: "GENESIS").take(16)}...",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = ElectricCyan
                )
                OutlinedButton(
                    onClick = onVerifyCryptoLedger,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("verify_crypto_ledger_button")
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Verify SHA-256 Chain", style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.height(8.dp))

            // Ledger Storage Quota & Manual Maintenance Panel
            val storageTint = when {
                ledgerStorageMetrics.isOverLimit -> CrimsonLock
                ledgerStorageMetrics.isNearLimit -> AmberSignal
                else -> SovereignEmerald
            }
            val storageLabel = when {
                ledgerStorageMetrics.isOverLimit -> "LIMIT REACHED"
                ledgerStorageMetrics.isNearLimit -> "NEAR LIMIT"
                else -> "HEALTHY"
            }
            val usedKb = (ledgerStorageMetrics.estimatedBytes / 1024L).coerceAtLeast(if (ledgerStorageMetrics.totalEntries > 0) 1L else 0L)
            val limitKb = (ledgerStorageMetrics.softLimitBytes / 1024L).coerceAtLeast(1L)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, storageTint.copy(alpha = 0.45f), MaterialTheme.shapes.small)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Local Storage: ${ledgerStorageMetrics.totalEntries} / ${ledgerStorageMetrics.softLimitEntries} blocks · ~${usedKb} KB / ${limitKb} KB",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StatusBeaconPill(storageLabel, storageTint)
                }
                LinearProgressIndicator(
                    progress = { ledgerStorageMetrics.usageRatio.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small),
                    color = storageTint,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showArchivePruneDialog = true },
                        enabled = cryptoLedger.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).testTag("archive_prune_ledger_button")
                    ) {
                        Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Archive & Prune", style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = { showSecureWipeDialog = true },
                        enabled = cryptoLedger.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonLock),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).testTag("secure_wipe_ledger_button")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Secure Wipe", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("ALL", "LEDGER_CHECKPOINT", "AGENT_ACTION", "FILE_CHANGE", "MODEL_INTERACTION", "GIT_CREDENTIAL", "AUTH_VAULT", "BACKUP_EXPORT").forEach { kind ->
                    FilterChip(
                        selected = ledgerFilter == kind,
                        onClick = { ledgerFilter = kind },
                        label = { Text(kind.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            val visibleBlocks = remember(cryptoLedger, ledgerFilter) {
                if (ledgerFilter == "ALL") cryptoLedger.take(25)
                else cryptoLedger.filter { it.eventType == ledgerFilter }.take(25)
            }
            if (visibleBlocks.isEmpty()) {
                Text(
                    "No cryptographic blocks match this filter yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    visibleBlocks.forEach { block ->
                        val tint = when (block.verdict) {
                            "DENY", "ERROR" -> CrimsonLock
                            "ALLOW" -> SovereignEmerald
                            else -> ElectricCyan
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                                .padding(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "#${block.sequenceNumber} · ${block.eventType} · ${block.actor}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "${timeFormat.format(Date(block.timestamp))} · ${block.verdict}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = tint
                                )
                            }
                            Text(
                                "${block.target} — ${block.payloadSummary}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "prev:${block.previousEntryHash.take(10)} -> sha:${block.entryHash.take(16)}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = ElectricCyan.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }

        // Zero-Trust Security Event Log
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Zero-Trust Security Event Log (${auditLogs.size})", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onClearAuditLogs) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear audit logs")
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                auditLogs.take(20).forEach { log ->
                    val tint = when (log.verdict) {
                        "DENY" -> CrimsonLock
                        "ALLOW" -> SovereignEmerald
                        else -> ElectricCyan
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(log.verdict, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = tint, fontWeight = FontWeight.Bold)
                        Text(
                            "${timeFormat.format(Date(log.timestamp))} [${log.category}] ${log.target} — ${log.details}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showArchivePruneDialog) {
        LedgerArchivePruneDialog(
            metrics = ledgerStorageMetrics,
            onDismiss = { showArchivePruneDialog = false },
            onArchiveOnly = onArchiveLedgerOnly,
            onArchiveAndPrune = onArchiveAndPruneLedger
        )
    }

    if (showSecureWipeDialog) {
        LedgerSecureWipeDialog(
            metrics = ledgerStorageMetrics,
            onDismiss = { showSecureWipeDialog = false },
            onArchiveThenWipe = onArchiveAndWipeLedger,
            onDirectWipe = onDirectWipeLedger
        )
    }

    if (showFactoryResetDialog) {
        FactoryResetProductionDialog(
            onDismiss = { showFactoryResetDialog = false },
            onConfirmReset = onFactoryResetToProduction
        )
    }
}

@Composable
private fun CreateEnterpriseAccountDialog(
    onDismiss: () -> Unit,
    onCreate: (orgName: String, handle: String, tier: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var tier by remember { mutableStateOf("ENTERPRISE_PROD") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Isolated Enterprise Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Organization / Account Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = handle, onValueChange = { handle = it }, label = { Text("Handle (e.g. client-alpha)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("SOVEREIGN_PERSONAL", "ENTERPRISE_PROD", "CLIENT_SANDBOX").forEach { t ->
                        FilterChip(selected = tier == t, onClick = { tier = t }, label = { Text(t.substringAfter('_'), style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank()) { onCreate(name, handle, tier); onDismiss() } }) { Text("Provision Account") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddWorkforceAgentDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, role: String, directive: String, autonomy: String, accentHex: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("BACKEND_ENGINEER") }
    var directive by remember { mutableStateOf("Architect reliable APIs, data pipelines, and automated verification tests.") }
    val roles = listOf("ARCHITECT", "UI_BUILDER", "BACKEND_ENGINEER", "SECURITY_AUDITOR", "DEVOPS_GITHUB")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Specialist Workforce Agent") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Agent Name (e.g. Atlas API)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    roles.forEach { r ->
                        FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                OutlinedTextField(value = directive, onValueChange = { directive = it }, label = { Text("System Directive") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank()) {
                    onAdd(name, role, directive, "AUTO_CODE", "#38BDF8")
                    onDismiss()
                }
            }) { Text("Add Agent") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditWorkforceAgentDialog(
    agent: WorkforceAgentEntity,
    onDismiss: () -> Unit,
    onSave: (WorkforceAgentEntity) -> Unit
) {
    var name by remember(agent.id) { mutableStateOf(agent.name) }
    var directive by remember(agent.id) { mutableStateOf(agent.directive) }
    var autonomy by remember(agent.id) { mutableStateOf(agent.autonomyLevel) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Agent System Prompt") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Agent Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("AUTO_CODE", "SUPERVISED", "ADVISORY").forEach { mode ->
                        FilterChip(
                            selected = autonomy == mode,
                            onClick = { autonomy = mode },
                            label = { Text(mode, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = directive,
                    onValueChange = { directive = it },
                    label = { Text("Custom System Prompt / Directive") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank() && directive.isNotBlank()) {
                    onSave(agent.copy(name = name.trim(), directive = directive.trim(), autonomyLevel = autonomy))
                }
            }) { Text("Save Prompt") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
