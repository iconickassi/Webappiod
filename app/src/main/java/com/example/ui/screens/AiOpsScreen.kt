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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AiOpsPolicyEntity
import com.example.data.local.ConnectedPlatformEntity
import com.example.data.local.EnterpriseAccountEntity
import com.example.data.local.GitHubAccountEntity
import com.example.data.local.WorkforceAgentEntity
import com.example.data.local.WorkspaceProjectEntity
import com.example.data.preferences.SovereignSettings
import com.example.engine.integrations.GitHubBranchInfo
import com.example.engine.integrations.GitHubIssueInfo
import com.example.engine.integrations.GitHubPullRequestInfo
import com.example.engine.integrations.GitHubWorkflowRunInfo
import com.example.engine.integrations.OpsPipelinePlaybook
import com.example.engine.integrations.ParsedOpsRun
import com.example.ui.components.ConnectedPlatformEditorDialog
import com.example.ui.components.OpsStageTimeline
import com.example.ui.components.SovereignCard
import com.example.ui.components.StatusBeaconPill
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AiOpsTab(val label: String) {
    PIPELINES("Pipelines"),
    GITHUB_CI("GitHub CI/CD"),
    PLATFORMS("Platforms"),
    GOVERNANCE("AI Governance")
}

@Composable
fun AiOpsScreen(
    activeAccount: EnterpriseAccountEntity?,
    activeProject: WorkspaceProjectEntity?,
    workforce: List<WorkforceAgentEntity>,
    settings: SovereignSettings,
    policy: AiOpsPolicyEntity?,
    githubAccounts: List<GitHubAccountEntity>,
    platforms: List<ConnectedPlatformEntity>,
    opsRuns: List<ParsedOpsRun>,
    branches: List<GitHubBranchInfo>,
    pullRequests: List<GitHubPullRequestInfo>,
    workflowRuns: List<GitHubWorkflowRunInfo>,
    issues: List<GitHubIssueInfo>,
    isBusy: Boolean,
    liveStatus: String?,
    onAssignGitHubAccountToProject: (Long?) -> Unit,
    onUpdatePolicy: (AiOpsPolicyEntity) -> Unit,
    onToggleFreeze: () -> Unit,
    onSavePlatform: (ConnectedPlatformEntity) -> Unit,
    onDeletePlatform: (Long) -> Unit,
    onProbePlatform: (ConnectedPlatformEntity) -> Unit,
    onDispatchPlatform: (ConnectedPlatformEntity) -> Unit,
    onLaunchPlaybook: (OpsPipelinePlaybook, String, String, String) -> Unit,
    onApproveRun: (Long) -> Unit,
    onRejectRun: (Long) -> Unit,
    onClearRuns: () -> Unit,
    onGenerateCiWorkflow: () -> Unit,
    onRefreshGitHubTelemetry: (String) -> Unit,
    onDispatchWorkflow: (String, String, String) -> Unit,
    onHandoffIssueToOperator: (GitHubIssueInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(AiOpsTab.PIPELINES) }
    var showPlatformDialog by remember { mutableStateOf(false) }
    var editingPlatform by remember { mutableStateOf<ConnectedPlatformEntity?>(null) }

    val effectivePolicy = policy ?: AiOpsPolicyEntity(accountId = activeAccount?.id ?: 1L)
    val isFrozen = effectivePolicy.autonomyMode == "EMERGENCY_FREEZE"
    val pendingApprovals = opsRuns.filter { it.entity.status == "PENDING_APPROVAL" }
    val enabledPlatformsCount = platforms.count { it.enabled }
    val assignedGithub = githubAccounts.find { it.id == activeProject?.assignedGithubAccountId }

    var repoSlug by remember(activeProject?.githubRepo) { mutableStateOf(activeProject?.githubRepo.orEmpty()) }
    var targetBranch by remember(activeProject?.githubBranch) {
        mutableStateOf(activeProject?.githubBranch?.ifBlank { "main" } ?: "main")
    }
    var commitMessage by remember { mutableStateOf("Aegis Autonomous DevOps release") }

    Box(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 980.dp)) {
            // Command Center Top Strip
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.PrecisionManufacturing,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text("Autonomous AI Ops", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "${activeProject?.name ?: "No Project"} · GitHub: ${assignedGithub?.label ?: "Local-Only"} · $enabledPlatformsCount platform(s) active",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val modeColor = when (effectivePolicy.autonomyMode) {
                                "GUARDED_AUTONOMOUS" -> SovereignEmerald
                                "EMERGENCY_FREEZE" -> CrimsonLock
                                else -> AmberSignal
                            }
                            StatusBeaconPill(
                                label = when (effectivePolicy.autonomyMode) {
                                    "GUARDED_AUTONOMOUS" -> "AUTONOMOUS"
                                    "EMERGENCY_FREEZE" -> "FROZEN"
                                    else -> "SUPERVISED"
                                },
                                accentColor = modeColor
                            )
                            OutlinedButton(
                                onClick = onToggleFreeze,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (isFrozen) SovereignEmerald else CrimsonLock
                                ),
                                border = BorderStroke(1.dp, if (isFrozen) SovereignEmerald else CrimsonLock),
                                modifier = Modifier.testTag("ai_ops_freeze_button")
                            ) {
                                Icon(
                                    if (isFrozen) Icons.Default.PlayArrow else Icons.Default.PauseCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.size(4.dp))
                                Text(if (isFrozen) "Resume" else "Freeze", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    if (liveStatus != null || isBusy) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                            }
                            Text(
                                text = liveStatus ?: "Executing autonomous DevOps operation...",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = if (liveStatus?.startsWith("ZERO-TRUST") == true) CrimsonLock else ElectricCyan
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiOpsTab.entries.forEach { tab ->
                            val icon = when (tab) {
                                AiOpsTab.PIPELINES -> Icons.Default.RocketLaunch
                                AiOpsTab.GITHUB_CI -> Icons.Default.Hub
                                AiOpsTab.PLATFORMS -> Icons.Default.CloudQueue
                                AiOpsTab.GOVERNANCE -> Icons.Default.Shield
                            }
                            val badge = if (tab == AiOpsTab.PIPELINES && pendingApprovals.isNotEmpty()) {
                                " (${pendingApprovals.size})"
                            } else ""
                            FilterChip(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("${tab.label}$badge", style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("ai_ops_tab_${tab.name}")
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (activeTab) {
                    AiOpsTab.PIPELINES -> {
                        if (pendingApprovals.isNotEmpty()) {
                            item {
                                ApprovalQueueCard(
                                    pendingRuns = pendingApprovals,
                                    isBusy = isBusy,
                                    onApprove = onApproveRun,
                                    onReject = onRejectRun
                                )
                            }
                        }

                        item {
                            PlaybookLauncherCard(
                                repoSlug = repoSlug,
                                branch = targetBranch,
                                commitMessage = commitMessage,
                                airGapEnforced = settings.airGapEnforced,
                                policy = effectivePolicy,
                                githubAccounts = githubAccounts,
                                assignedGithubAccountId = activeProject?.assignedGithubAccountId,
                                isBusy = isBusy,
                                onAssignGitHubAccount = onAssignGitHubAccountToProject,
                                onRepoChange = { repoSlug = it },
                                onBranchChange = { targetBranch = it },
                                onCommitChange = { commitMessage = it },
                                onLaunch = { pb -> onLaunchPlaybook(pb, repoSlug, targetBranch, commitMessage) }
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Autonomous Pipeline Runs (${opsRuns.size})", style = MaterialTheme.typography.titleMedium)
                                if (opsRuns.isNotEmpty()) {
                                    IconButton(onClick = onClearRuns) {
                                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear pipeline history")
                                    }
                                }
                            }
                        }

                        if (opsRuns.isEmpty()) {
                            item {
                                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "No DevOps pipeline runs yet. Select a playbook above to run Sentinel security verification, auto-branching, PR creation, GitHub Actions dispatch, or multi-platform deployment.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(opsRuns, key = { it.entity.id }) { parsed ->
                                OpsRunHistoryCard(
                                    run = parsed,
                                    isBusy = isBusy,
                                    onApprove = onApproveRun,
                                    onReject = onRejectRun
                                )
                            }
                        }
                    }

                    AiOpsTab.GITHUB_CI -> {
                        item {
                            GitHubCiOpsSection(
                                repoSlug = repoSlug,
                                branch = targetBranch,
                                githubAccounts = githubAccounts,
                                assignedGithubAccountId = activeProject?.assignedGithubAccountId,
                                branches = branches,
                                pullRequests = pullRequests,
                                workflowRuns = workflowRuns,
                                issues = issues,
                                isBusy = isBusy,
                                airGapEnforced = settings.airGapEnforced,
                                onAssignGitHubAccount = onAssignGitHubAccountToProject,
                                onRepoChange = { repoSlug = it },
                                onBranchChange = { targetBranch = it },
                                onRefresh = { onRefreshGitHubTelemetry(repoSlug) },
                                onGenerateCiWorkflow = onGenerateCiWorkflow,
                                onDispatchWorkflow = { wf -> onDispatchWorkflow(repoSlug, wf, targetBranch) },
                                onHandoffIssue = onHandoffIssueToOperator
                            )
                        }
                    }

                    AiOpsTab.PLATFORMS -> {
                        item {
                            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Connected Platforms Hub (${platforms.size})", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Zero-Trust opt-in connectors. Nothing is pre-enabled — add only the endpoints you explicitly authorize, scoped per-project or workspace-wide.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            editingPlatform = null
                                            showPlatformDialog = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("add_connected_platform_button")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Connect")
                                    }
                                }
                            }
                        }

                        if (platforms.isEmpty()) {
                            item {
                                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.Shield, contentDescription = null, tint = SovereignEmerald)
                                        Text("Zero-Trust Clean Slate (0 Integrations)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "No third-party integrations are pre-configured or active by default. Tap 'Connect' above only when you want to add a custom webhook, GitHub Actions workflow, or cloud deploy hook.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(platforms, key = { it.id }) { platform ->
                                ConnectedPlatformCard(
                                    platform = platform,
                                    isBusy = isBusy,
                                    onToggleEnabled = { onSavePlatform(platform.copy(enabled = !platform.enabled)) },
                                    onEdit = {
                                        editingPlatform = platform
                                        showPlatformDialog = true
                                    },
                                    onDelete = { onDeletePlatform(platform.id) },
                                    onProbe = { onProbePlatform(platform) },
                                    onDispatch = { onDispatchPlatform(platform) }
                                )
                            }
                        }
                    }

                    AiOpsTab.GOVERNANCE -> {
                        item {
                            AiGovernancePolicySection(
                                policy = effectivePolicy,
                                workforce = workforce,
                                onUpdatePolicy = onUpdatePolicy
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPlatformDialog) {
        ConnectedPlatformEditorDialog(
            accountId = activeAccount?.id ?: 1L,
            existing = editingPlatform,
            activeProjectId = activeProject?.id,
            activeProjectName = activeProject?.name,
            onDismiss = { showPlatformDialog = false },
            onSave = onSavePlatform
        )
    }
}

@Composable
private fun ApprovalQueueCard(
    pendingRuns: List<ParsedOpsRun>,
    isBusy: Boolean,
    onApprove: (Long) -> Unit,
    onReject: (Long) -> Unit
) {
    SovereignCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.GppGood, contentDescription = null, tint = AmberSignal)
            Text("Pending Human Approval (${pendingRuns.size})", style = MaterialTheme.typography.titleMedium, color = AmberSignal)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Supervised Approval mode paused these DevOps operations after local Sentinel preflight checks. Approve to execute remote GitHub/platform steps.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            pendingRuns.forEach { run ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, AmberSignal.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(run.entity.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${run.entity.assignedAgent} · ${run.entity.targetRepo.ifBlank { "Connected Platforms" }}@${run.entity.targetBranch}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OpsStageTimeline(stages = run.stages)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApprove(run.entity.id) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("approve_ops_run_${run.entity.id}")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Approve & Execute")
                        }
                        OutlinedButton(
                            onClick = { onReject(run.entity.id) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(0.6f)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Reject")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybookLauncherCard(
    repoSlug: String,
    branch: String,
    commitMessage: String,
    airGapEnforced: Boolean,
    policy: AiOpsPolicyEntity,
    githubAccounts: List<GitHubAccountEntity>,
    assignedGithubAccountId: Long?,
    isBusy: Boolean,
    onAssignGitHubAccount: (Long?) -> Unit,
    onRepoChange: (String) -> Unit,
    onBranchChange: (String) -> Unit,
    onCommitChange: (String) -> Unit,
    onLaunch: (OpsPipelinePlaybook) -> Unit
) {
    SovereignCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Autonomous DevOps Playbooks", style = MaterialTheme.typography.titleMedium)
            }
            if (airGapEnforced) {
                StatusBeaconPill("AIR-GAP ON", AmberSignal)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Lead Agent: ${policy.opsLeadAgentName} · Protected branches (${policy.protectedBranchesCsv}) automatically route via feature branch + PR.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Text("Dedicated GitHub Account for This Project", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = assignedGithubAccountId == null,
                onClick = { onAssignGitHubAccount(null) },
                label = { Text("Local Only (None)", style = MaterialTheme.typography.labelSmall) }
            )
            githubAccounts.forEach { acc ->
                FilterChip(
                    selected = assignedGithubAccountId == acc.id,
                    onClick = { onAssignGitHubAccount(acc.id) },
                    label = { Text(acc.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = repoSlug,
                onValueChange = onRepoChange,
                label = { Text("GitHub Repo (owner/repo)") },
                singleLine = true,
                modifier = Modifier.weight(0.65f).testTag("ops_repo_input")
            )
            OutlinedTextField(
                value = branch,
                onValueChange = onBranchChange,
                label = { Text("Branch") },
                singleLine = true,
                modifier = Modifier.weight(0.35f)
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = commitMessage,
            onValueChange = onCommitChange,
            label = { Text("Autonomous Commit / Release Message") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OpsPipelinePlaybook.entries.forEach { playbook ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(playbook.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                playbook.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onLaunch(playbook) },
                            enabled = !isBusy,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("launch_playbook_${playbook.code}")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Run", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpsRunHistoryCard(
    run: ParsedOpsRun,
    isBusy: Boolean,
    onApprove: (Long) -> Unit,
    onReject: (Long) -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val statusColor = when (run.entity.status) {
        "SUCCEEDED" -> SovereignEmerald
        "PENDING_APPROVAL", "PARTIAL_BLOCKED" -> AmberSignal
        "FAILED", "REJECTED" -> CrimsonLock
        else -> ElectricCyan
    }

    SovereignCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(run.entity.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "${timeFormat.format(Date(run.entity.createdAt))} · ${run.entity.assignedAgent} · ${run.entity.targetRepo.ifBlank { "Local/Platforms" }}@${run.entity.targetBranch}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusBeaconPill(run.entity.status.replace('_', ' '), statusColor)
        }
        Spacer(Modifier.height(6.dp))
        Text(run.entity.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        if (run.stages.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            OpsStageTimeline(stages = run.stages)
        }
        if (run.entity.status == "PENDING_APPROVAL") {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onApprove(run.entity.id) }, enabled = !isBusy, modifier = Modifier.weight(1f)) {
                    Text("Approve & Execute")
                }
                OutlinedButton(onClick = { onReject(run.entity.id) }, enabled = !isBusy, modifier = Modifier.weight(0.6f)) {
                    Text("Reject")
                }
            }
        }
    }
}

@Composable
private fun GitHubCiOpsSection(
    repoSlug: String,
    branch: String,
    githubAccounts: List<GitHubAccountEntity>,
    assignedGithubAccountId: Long?,
    branches: List<GitHubBranchInfo>,
    pullRequests: List<GitHubPullRequestInfo>,
    workflowRuns: List<GitHubWorkflowRunInfo>,
    issues: List<GitHubIssueInfo>,
    isBusy: Boolean,
    airGapEnforced: Boolean,
    onAssignGitHubAccount: (Long?) -> Unit,
    onRepoChange: (String) -> Unit,
    onBranchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onGenerateCiWorkflow: () -> Unit,
    onDispatchWorkflow: (String) -> Unit,
    onHandoffIssue: (GitHubIssueInfo) -> Unit
) {
    var workflowFile by remember { mutableStateOf("aegis-ci.yml") }
    val assignedAcc = githubAccounts.find { it.id == assignedGithubAccountId }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("GitHub Autonomous CI/CD & Repo Control", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (airGapEnforced) "Air-Gap is ON: you can generate .github/workflows/aegis-ci.yml locally; disable Air-Gap in Enterprise > Zero-Trust to sync live GitHub Actions."
                else "Using dedicated identity: ${assignedAcc?.label ?: "None assigned (select below or add in Enterprise > GitHub & Deploy)"}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (githubAccounts.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = assignedGithubAccountId == null,
                        onClick = { onAssignGitHubAccount(null) },
                        label = { Text("Local Only", style = MaterialTheme.typography.labelSmall) }
                    )
                    githubAccounts.forEach { acc ->
                        FilterChip(
                            selected = assignedGithubAccountId == acc.id,
                            onClick = { onAssignGitHubAccount(acc.id) },
                            label = { Text(acc.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = repoSlug,
                    onValueChange = onRepoChange,
                    label = { Text("Repository (owner/repo)") },
                    singleLine = true,
                    modifier = Modifier.weight(0.65f)
                )
                OutlinedTextField(
                    value = branch,
                    onValueChange = onBranchChange,
                    label = { Text("Ref") },
                    singleLine = true,
                    modifier = Modifier.weight(0.35f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRefresh,
                    enabled = !isBusy && repoSlug.isNotBlank(),
                    modifier = Modifier.weight(1f).testTag("sync_github_ops_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Sync Live Repo")
                }
                OutlinedButton(
                    onClick = onGenerateCiWorkflow,
                    modifier = Modifier.weight(1f).testTag("generate_ci_yaml_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Generate CI YAML")
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = workflowFile,
                    onValueChange = { workflowFile = it },
                    label = { Text("Actions Workflow File") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onDispatchWorkflow(workflowFile) },
                    enabled = !isBusy && repoSlug.isNotBlank() && workflowFile.isNotBlank(),
                    modifier = Modifier.testTag("dispatch_workflow_button")
                ) {
                    Text("Dispatch")
                }
            }
        }

        // Branches & Pull Requests Summary
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Text("Branches (${branches.size}) & Open Pull Requests (${pullRequests.size})", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            if (branches.isEmpty() && pullRequests.isEmpty()) {
                Text(
                    "Tap 'Sync Live Repo' above after configuring your GitHub PAT to inspect branches and Pull Requests.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                if (branches.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        branches.forEach { b ->
                            FilterChip(
                                selected = branch == b.name,
                                onClick = { onBranchChange(b.name) },
                                label = {
                                    Text(
                                        "${b.name}${if (b.isProtected) " 🔒" else ""}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
                if (pullRequests.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        pullRequests.forEach { pr ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .background(MaterialTheme.colorScheme.background)
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("#${pr.number} ${pr.title}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${pr.headRef} -> ${pr.baseRef} · @${pr.author}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBeaconPill(pr.state.uppercase(), SovereignEmerald)
                            }
                        }
                    }
                }
            }
        }

        // GitHub Actions Runs
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Text("GitHub Actions Runs (${workflowRuns.size})", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            if (workflowRuns.isEmpty()) {
                Text(
                    "No Actions runs loaded yet. Use 'Generate CI YAML' + Full CI/CD Release or 'Sync Live Repo'.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    workflowRuns.forEach { wf ->
                        val tint = when (wf.conclusion.lowercase()) {
                            "success" -> SovereignEmerald
                            "failure" -> CrimsonLock
                            else -> AmberSignal
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.background)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(wf.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${wf.branch} · ${wf.event} · ${wf.status}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBeaconPill(wf.conclusion.uppercase(), tint)
                        }
                    }
                }
            }
        }

        // Open Issues -> AI Operator Handoff
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text("Issue Triage -> Primary Operator (${issues.size})", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            if (issues.isEmpty()) {
                Text(
                    "No open GitHub issues synced. Sync a repo to delegate issues straight to your Primary Operator.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    issues.forEach { iss ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.background)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("#${iss.number} ${iss.title}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "@${iss.author}" + if (iss.labels.isNotEmpty()) " · ${iss.labels.joinToString()}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = { onHandoffIssue(iss) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("AI Fix", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectedPlatformCard(
    platform: ConnectedPlatformEntity,
    isBusy: Boolean,
    onToggleEnabled: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onProbe: () -> Unit,
    onDispatch: () -> Unit
) {
    val statusColor = when (platform.lastStatus) {
        "HEALTHY", "DISPATCHED" -> SovereignEmerald
        "BLOCKED" -> AmberSignal
        "ERROR" -> CrimsonLock
        else -> ElectricCyan
    }

    SovereignCard(modifier = Modifier.fillMaxWidth()) {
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
                    Text(platform.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    StatusBeaconPill(platform.environmentLabel.uppercase(), MaterialTheme.colorScheme.secondary)
                    StatusBeaconPill(
                        if (platform.assignedProjectId != null) "PROJECT-ONLY" else "ALL PROJECTS",
                        if (platform.assignedProjectId != null) ElectricCyan else AmberSignal
                    )
                }
                Text(
                    "${platform.platformType.replace('_', ' ')} · ${platform.endpointUrl.ifBlank { "Endpoint not configured" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = platform.enabled, onCheckedChange = { onToggleEnabled() })
        }
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusBeaconPill(platform.lastStatus, statusColor)
            Text(
                platform.lastStatusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onProbe,
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Probe", style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = onDispatch,
                    enabled = !isBusy && platform.enabled,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Deploy Now", style = MaterialTheme.typography.labelSmall)
                }
            }
            Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit platform")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete platform")
                }
            }
        }
    }
}

@Composable
private fun AiGovernancePolicySection(
    policy: AiOpsPolicyEntity,
    workforce: List<WorkforceAgentEntity>,
    onUpdatePolicy: (AiOpsPolicyEntity) -> Unit
) {
    var mode by remember(policy.autonomyMode) { mutableStateOf(policy.autonomyMode) }
    var requireAudit by remember(policy.requireSecurityAuditGate) { mutableStateOf(policy.requireSecurityAuditGate) }
    var requireSnap by remember(policy.requirePreDeploySnapshot) { mutableStateOf(policy.requirePreDeploySnapshot) }
    var enforcePr by remember(policy.enforcePrForProtectedBranches) { mutableStateOf(policy.enforcePrForProtectedBranches) }
    var autoTriggerPlatforms by remember(policy.autoTriggerConnectedPlatforms) { mutableStateOf(policy.autoTriggerConnectedPlatforms) }
    var protectedBranches by remember(policy.protectedBranchesCsv) { mutableStateOf(policy.protectedBranchesCsv) }
    var branchPrefix by remember(policy.defaultBranchPrefix) { mutableStateOf(policy.defaultBranchPrefix) }
    var maxFiles by remember(policy.maxFilesPerAutoCommit) { mutableFloatStateOf(policy.maxFilesPerAutoCommit.toFloat()) }
    var leadAgent by remember(policy.opsLeadAgentName) { mutableStateOf(policy.opsLeadAgentName) }

    SovereignCard(modifier = Modifier.fillMaxWidth()) {
        Text("AI Autonomy & DevOps Guardrails", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "Control how autonomous agents interact with GitHub branches, Pull Requests, CI workflows, and external deployment platforms.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        Text("Autonomy Mode", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "SUPERVISED_APPROVAL" to "Supervised Approval",
                "GUARDED_AUTONOMOUS" to "Guarded Autonomous",
                "EMERGENCY_FREEZE" to "Emergency Freeze"
            ).forEach { (code, label) ->
                FilterChip(
                    selected = mode == code,
                    onClick = { mode = code },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("autonomy_mode_$code")
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Require Sentinel Security Audit PASS Gate", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Switch(checked = requireAudit, onCheckedChange = { requireAudit = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Auto-Seal Local SHA-256 Snapshot Pre-Deploy", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Switch(checked = requireSnap, onCheckedChange = { requireSnap = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Enforce Feature Branch + PR on Protected Branches", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Switch(checked = enforcePr, onCheckedChange = { enforcePr = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Auto-Fanout Connected Platforms on Release", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Switch(checked = autoTriggerPlatforms, onCheckedChange = { autoTriggerPlatforms = it })
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = protectedBranches,
            onValueChange = { protectedBranches = it },
            label = { Text("Protected Branches (CSV)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = branchPrefix,
            onValueChange = { branchPrefix = it },
            label = { Text("Autonomous Feature Branch Prefix") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Text("Max Files Per Autonomous Commit: ${maxFiles.toInt()}", style = MaterialTheme.typography.labelSmall)
        Slider(value = maxFiles, onValueChange = { maxFiles = it }, valueRange = 5f..40f)

        if (workforce.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Assigned DevOps Lead Agent", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                workforce.filter { it.enabled }.forEach { agent ->
                    FilterChip(
                        selected = leadAgent == agent.name,
                        onClick = { leadAgent = agent.name },
                        label = { Text(agent.name, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                onUpdatePolicy(
                    policy.copy(
                        autonomyMode = mode,
                        requireSecurityAuditGate = requireAudit,
                        requirePreDeploySnapshot = requireSnap,
                        enforcePrForProtectedBranches = enforcePr,
                        protectedBranchesCsv = protectedBranches.trim(),
                        defaultBranchPrefix = branchPrefix.trim().ifBlank { "aegis/ops-" },
                        maxFilesPerAutoCommit = maxFiles.toInt(),
                        autoTriggerConnectedPlatforms = autoTriggerPlatforms,
                        opsLeadAgentName = leadAgent
                    )
                )
            },
            modifier = Modifier.fillMaxWidth().testTag("save_ai_ops_policy_button")
        ) {
            Text("Save AI Management Policy")
        }
    }
}
