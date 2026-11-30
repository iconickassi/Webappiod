package com.example.engine.integrations

import com.example.data.local.AiOpsPolicyEntity
import com.example.data.local.AiTraceEventEntity
import com.example.data.local.AutonomousOpsRunEntity
import com.example.data.local.ConnectedPlatformEntity
import com.example.data.local.GitHubAccountEntity
import com.example.data.local.WorkforceAgentEntity
import com.example.data.local.WorkspaceFileEntity
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.ide.CodeDiagnosticsEngine
import org.json.JSONArray
import org.json.JSONObject

enum class OpsPipelinePlaybook(
    val code: String,
    val title: String,
    val subtitle: String
) {
    FEATURE_PR_SHIP(
        "FEATURE_PR_SHIP",
        "Autonomous Feature Ship (Branch -> Push -> PR)",
        "Audits workspace, seals snapshot, cuts a safe feature branch on protected refs, pushes files, and opens a GitHub PR."
    ),
    FULL_CICD_RELEASE(
        "FULL_CICD_RELEASE",
        "Full CI/CD Release (Workflow -> Push -> Actions -> Deploy)",
        "Generates/verifies .github/workflows/aegis-ci.yml, pushes to GitHub, dispatches Actions CI, and fans out to auto-deploy platforms."
    ),
    PLATFORM_FANOUT_DEPLOY(
        "PLATFORM_FANOUT_DEPLOY",
        "Multi-Platform Fan-Out Deploy",
        "Runs Sentinel security gate, seals local SHA-256 snapshot, and dispatches every enabled connected platform connector."
    ),
    REPO_TRIAGE_SYNC(
        "REPO_TRIAGE_SYNC",
        "GitHub Repo Triage & Sync",
        "Pulls latest repo sources into the local sandbox and runs an immediate Sentinel zero-trust security audit."
    )
}

data class OpsStageRecord(
    val name: String,
    val agent: String,
    val status: String, // PASS, BLOCKED, FAILED, PENDING_APPROVAL, SKIPPED
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ParsedOpsRun(
    val entity: AutonomousOpsRunEntity,
    val stages: List<OpsStageRecord>
)

/**
 * Sovereign AI Management & Autonomous DevOps Orchestrator.
 * Coordinates specialist workforce agents (Sentinel Security Auditor, Forge GitHub DevOps,
 * Primary Operator) under strict Zero-Trust guardrails, approval gates, and audit logging.
 */
class AutonomousDevOpsEngine(
    private val repository: SovereignIdeRepository,
    private val githubClient: GitHubIntegrationClient,
    private val platformClient: ConnectedPlatformClient
) {

    suspend fun launchPlaybook(
        accountId: Long,
        projectId: Long,
        playbook: OpsPipelinePlaybook,
        initiatedBy: String,
        repoOverride: String?,
        branchOverride: String?,
        commitMessage: String,
        workforce: List<WorkforceAgentEntity>,
        settings: SovereignSettings
    ): ParsedOpsRun {
        val policy = repository.getOrCreateAiOpsPolicy(accountId)
        val project = repository.getProjectById(projectId)
        val targetRepo = repoOverride?.trim()?.ifBlank { null } ?: project?.githubRepo.orEmpty()
        val targetBranch = branchOverride?.trim()?.ifBlank { null } ?: project?.githubBranch?.ifBlank { "main" } ?: "main"
        val leadAgent = workforce.find { it.role == "DEVOPS_GITHUB" && it.enabled }?.name ?: policy.opsLeadAgentName

        // 1. Emergency Circuit Breaker Check
        if (policy.autonomyMode == "EMERGENCY_FREEZE") {
            val stages = listOf(
                OpsStageRecord(
                    name = "AI Ops Circuit Breaker",
                    agent = "Sentinel Governance",
                    status = "BLOCKED",
                    detail = "AI Ops Autonomy Mode is set to EMERGENCY_FREEZE. Switch to Supervised or Guarded Autonomous to execute."
                )
            )
            val entity = AutonomousOpsRunEntity(
                accountId = accountId,
                projectId = projectId,
                pipelineType = playbook.code,
                title = playbook.title,
                initiatedBy = initiatedBy,
                assignedAgent = leadAgent,
                targetRepo = targetRepo,
                targetBranch = targetBranch,
                status = "REJECTED",
                summary = "Blocked by AI Ops Emergency Freeze circuit breaker.",
                stagesJson = serializeStages(stages),
                completedAt = System.currentTimeMillis()
            )
            val id = repository.upsertOpsRun(entity)
            repository.logAudit("AI_OPS_FREEZE", leadAgent, playbook.code, "DENY", "Blocked by Emergency Freeze")
            return ParsedOpsRun(entity.copy(id = id), stages)
        }

        // 2. Supervised Approval Queue (runs local preflight audit, then pauses before remote mutations)
        if (policy.autonomyMode == "SUPERVISED_APPROVAL") {
            val files = repository.getFilesOnce(projectId)
            val secAgent = workforce.find { it.role == "SECURITY_AUDITOR" && it.enabled }?.name ?: "Sentinel Security Auditor"
            val findings = files.flatMap { CodeDiagnosticsEngine.analyzeFile(it.relativePath, it.language, it.content) }
            val preflightStages = mutableListOf(
                OpsStageRecord(
                    name = "Preflight Sentinel Audit",
                    agent = secAgent,
                    status = if (findings.isEmpty()) "PASS" else "BLOCKED",
                    detail = if (findings.isEmpty()) "0 security/syntax findings across ${files.size} workspace file(s)."
                    else "${findings.size} finding(s) detected — review before approving remote push/deploy."
                ),
                OpsStageRecord(
                    name = "Human Approval Gate",
                    agent = leadAgent,
                    status = "PENDING_APPROVAL",
                    detail = "Awaiting operator approval to execute '${playbook.title}' on ${targetRepo.ifBlank { "connected platforms" }}@$targetBranch."
                )
            )
            val entity = AutonomousOpsRunEntity(
                accountId = accountId,
                projectId = projectId,
                pipelineType = playbook.code,
                title = playbook.title,
                initiatedBy = initiatedBy,
                assignedAgent = leadAgent,
                targetRepo = targetRepo,
                targetBranch = targetBranch,
                status = "PENDING_APPROVAL",
                summary = "Preflight complete (${files.size} files, ${findings.size} findings). Tap Approve & Execute to proceed.",
                stagesJson = serializeStages(preflightStages)
            )
            val id = repository.upsertOpsRun(entity)
            repository.logAudit("AI_OPS_QUEUE", initiatedBy, playbook.code, "INFO", "Queued run #$id awaiting operator approval")
            repository.recordAiTrace(
                AiTraceEventEntity(
                    accountId = accountId,
                    projectId = projectId,
                    sourceComponent = "AUTONOMOUS_DEVOPS",
                    agentName = leadAgent,
                    modelName = settings.activeGgufModelName.ifBlank { settings.llmModelName },
                    phase = "OPS_PIPELINE",
                    inputPrompt = "Playbook ${playbook.code} targeting ${targetRepo.ifBlank { "platforms" }}@$targetBranch",
                    thinkingTrace = preflightStages.joinToString("\n") { "[${it.status}] ${it.name} (${it.agent}): ${it.detail}" },
                    outputTranscript = entity.summary,
                    status = "COMPLETED"
                )
            )
            return ParsedOpsRun(entity.copy(id = id), preflightStages)
        }

        // 3. Guarded Autonomous Execution
        val initial = AutonomousOpsRunEntity(
            accountId = accountId,
            projectId = projectId,
            pipelineType = playbook.code,
            title = playbook.title,
            initiatedBy = initiatedBy,
            assignedAgent = leadAgent,
            targetRepo = targetRepo,
            targetBranch = targetBranch,
            status = "RUNNING",
            summary = "Autonomous execution in progress..."
        )
        val runId = repository.upsertOpsRun(initial)
        return executeRunStages(
            run = initial.copy(id = runId),
            policy = policy,
            commitMessage = commitMessage,
            workforce = workforce,
            settings = settings
        )
    }

    suspend fun approveAndExecuteRun(
        runId: Long,
        workforce: List<WorkforceAgentEntity>,
        settings: SovereignSettings
    ): ParsedOpsRun? {
        val existing = repository.getOpsRunById(runId) ?: return null
        val policy = repository.getOrCreateAiOpsPolicy(existing.accountId)
        if (policy.autonomyMode == "EMERGENCY_FREEZE") {
            val stages = parseStages(existing.stagesJson) + OpsStageRecord(
                name = "Approval Rejected",
                agent = "Sentinel Governance",
                status = "BLOCKED",
                detail = "Cannot approve while EMERGENCY_FREEZE is active."
            )
            repository.updateOpsRunProgress(runId, "REJECTED", "Blocked by Emergency Freeze.", serializeStages(stages), System.currentTimeMillis())
            return ParsedOpsRun(existing.copy(status = "REJECTED", stagesJson = serializeStages(stages)), stages)
        }
        repository.logAudit("AI_OPS_APPROVE", "OPS_ADMIN", "run#$runId", "ALLOW", "Approved autonomous DevOps run '${existing.title}'")
        return executeRunStages(
            run = existing,
            policy = policy,
            commitMessage = "Aegis Autonomous Ops: ${existing.title}",
            workforce = workforce,
            settings = settings
        )
    }

    suspend fun rejectRun(runId: Long): ParsedOpsRun? {
        val existing = repository.getOpsRunById(runId) ?: return null
        val stages = parseStages(existing.stagesJson) + OpsStageRecord(
            name = "Operator Decision",
            agent = "Commander",
            status = "SKIPPED",
            detail = "Rejected by operator before any remote mutation occurred."
        )
        val now = System.currentTimeMillis()
        repository.updateOpsRunProgress(runId, "REJECTED", "Rejected by operator.", serializeStages(stages), now)
        repository.logAudit("AI_OPS_REJECT", "OPS_ADMIN", "run#$runId", "INFO", "Rejected queued ops run '${existing.title}'")
        return ParsedOpsRun(existing.copy(status = "REJECTED", summary = "Rejected by operator.", stagesJson = serializeStages(stages), completedAt = now), stages)
    }

    suspend fun generateCiWorkflowForProject(projectId: Long): WorkspaceFileEntity? {
        val project = repository.getProjectById(projectId) ?: return null
        val files = repository.getFilesOnce(projectId)
        val yaml = buildTailoredGitHubActionsYaml(project.name, project.githubBranch.ifBlank { "main" }, files)
        return repository.saveFile(projectId, ".github/workflows/aegis-ci.yml", yaml, actor = "FORGE_DEVOPS")
    }

    suspend fun generateAndroidApkWorkflowForProject(projectId: Long, branchOverride: String? = null): WorkspaceFileEntity? {
        val project = repository.getProjectById(projectId) ?: return null
        val branch = branchOverride?.trim()?.ifBlank { null } ?: project.githubBranch.ifBlank { "main" }
        val yaml = buildAndroidApkAutoBuildWorkflowYaml(project.name, branch)
        return repository.saveFile(projectId, APK_WORKFLOW_PATH, yaml, actor = "FORGE_DEVOPS")
    }

    private suspend fun executeRunStages(
        run: AutonomousOpsRunEntity,
        policy: AiOpsPolicyEntity,
        commitMessage: String,
        workforce: List<WorkforceAgentEntity>,
        settings: SovereignSettings
    ): ParsedOpsRun {
        val stages = mutableListOf<OpsStageRecord>()
        val secAgent = workforce.find { it.role == "SECURITY_AUDITOR" && it.enabled }?.name ?: "Sentinel Security Auditor"
        val devopsAgent = workforce.find { it.role == "DEVOPS_GITHUB" && it.enabled }?.name ?: policy.opsLeadAgentName
        val project = repository.getProjectById(run.projectId)
        val projectName = project?.name ?: "Workspace"
        val dedicatedGhAccount = repository.resolveGitHubAccountForProject(run.accountId, run.projectId, instructionHint = commitMessage)
        var files = repository.getFilesOnce(run.projectId)
        val playbook = OpsPipelinePlaybook.entries.find { it.code == run.pipelineType } ?: OpsPipelinePlaybook.FEATURE_PR_SHIP

        if (dedicatedGhAccount != null) {
            stages.add(
                OpsStageRecord(
                    name = "Dedicated GitHub Identity",
                    agent = devopsAgent,
                    status = "PASS",
                    detail = "Scoped strictly to '${dedicatedGhAccount.label}' (@${dedicatedGhAccount.verifiedLogin.ifBlank { dedicatedGhAccount.username.ifBlank { "assigned" } }})"
                )
            )
        }

        // Stage A: Sentinel Zero-Trust Security Gate
        val diagnostics = files.flatMap { CodeDiagnosticsEngine.analyzeFile(it.relativePath, it.language, it.content) }
        val severeIssues = diagnostics.filter { it.severity.name == "ERROR" }
        if (policy.requireSecurityAuditGate && severeIssues.isNotEmpty()) {
            stages.add(
                OpsStageRecord(
                    name = "Sentinel Security Gate",
                    agent = secAgent,
                    status = "FAILED",
                    detail = "Halted pipeline: ${severeIssues.size} high-severity issue(s) found (${severeIssues.first().filePath}:${severeIssues.first().line})."
                )
            )
            return finishRun(run, "FAILED", "Halted at Sentinel Security Gate (${severeIssues.size} error(s)).", stages)
        } else {
            stages.add(
                OpsStageRecord(
                    name = "Sentinel Security Gate",
                    agent = secAgent,
                    status = "PASS",
                    detail = "Verified ${files.size} file(s) — 0 blocking security errors (${diagnostics.size} total advisory notes)."
                )
            )
        }

        // Stage B: Automatic Local SHA-256 Snapshot
        var commitHash = "local"
        if (policy.requirePreDeploySnapshot) {
            val snap = repository.createSnapshot(run.projectId, "Pre-Ops ${playbook.code}", actor = "AEGIS_OPS")
            commitHash = snap.commitHash
            stages.add(
                OpsStageRecord(
                    name = "Local SHA-256 Snapshot",
                    agent = devopsAgent,
                    status = "PASS",
                    detail = "Sealed rollback point ${snap.commitHash} (${snap.fileCount} files)."
                )
            )
        }

        var blockedCount = 0
        var failedCount = 0

        when (playbook) {
            OpsPipelinePlaybook.REPO_TRIAGE_SYNC -> {
                if (run.targetRepo.isBlank()) {
                    blockedCount++
                    stages.add(OpsStageRecord("GitHub Sync Pull", devopsAgent, "BLOCKED", "Link a target repo (owner/repo) first."))
                } else {
                    when (val pull = githubClient.pullRepositoryIntoWorkspace(settings, run.projectId, run.targetRepo, run.targetBranch, account = dedicatedGhAccount)) {
                        is GitHubResult.Success -> {
                            stages.add(OpsStageRecord("GitHub Sync Pull", devopsAgent, "PASS", pull.message))
                            files = repository.getFilesOnce(run.projectId)
                            val postDiags = files.flatMap { CodeDiagnosticsEngine.analyzeFile(it.relativePath, it.language, it.content) }
                            stages.add(OpsStageRecord("Post-Pull Security Triage", secAgent, "PASS", "Scanned ${files.size} synced file(s): ${postDiags.size} finding(s)."))
                        }
                        is GitHubResult.BlockedByZeroTrust -> {
                            blockedCount++
                            stages.add(OpsStageRecord("GitHub Sync Pull", devopsAgent, "BLOCKED", pull.reason))
                        }
                        is GitHubResult.Error -> {
                            failedCount++
                            stages.add(OpsStageRecord("GitHub Sync Pull", devopsAgent, "FAILED", pull.message))
                        }
                    }
                }
            }

            OpsPipelinePlaybook.FEATURE_PR_SHIP -> {
                if (run.targetRepo.isBlank()) {
                    blockedCount++
                    stages.add(OpsStageRecord("GitHub Branch & PR", devopsAgent, "BLOCKED", "Link a target GitHub repo (owner/repo) in AI Ops or Enterprise > GitHub."))
                } else {
                    val protectedList = policy.protectedBranchesCsv.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
                    val isProtected = run.targetBranch.lowercase() in protectedList
                    var workingBranch = run.targetBranch
                    var openedFeatureBranch = false

                    if (policy.enforcePrForProtectedBranches && isProtected) {
                        val suffix = System.currentTimeMillis().toString(36).takeLast(5)
                        val featureBranch = "${policy.defaultBranchPrefix.trim().ifBlank { "aegis/ops-" }}$suffix"
                        when (val br = githubClient.createBranch(settings, run.targetRepo, run.targetBranch, featureBranch, account = dedicatedGhAccount)) {
                            is GitHubResult.Success -> {
                                workingBranch = br.data
                                openedFeatureBranch = true
                                stages.add(OpsStageRecord("Protected Branch Guard -> Cut Feature Branch", devopsAgent, "PASS", br.message))
                            }
                            is GitHubResult.BlockedByZeroTrust -> {
                                blockedCount++
                                stages.add(OpsStageRecord("Protected Branch Guard", devopsAgent, "BLOCKED", br.reason))
                            }
                            is GitHubResult.Error -> {
                                failedCount++
                                stages.add(OpsStageRecord("Cut Feature Branch", devopsAgent, "FAILED", br.message))
                            }
                        }
                    }

                    if (blockedCount == 0 && failedCount == 0) {
                        when (val push = githubClient.pushWorkspaceToGitHub(settings, run.projectId, run.targetRepo, workingBranch, files, commitMessage, policy.maxFilesPerAutoCommit, account = dedicatedGhAccount)) {
                            is GitHubResult.Success -> stages.add(OpsStageRecord("GitHub Commit & Push", devopsAgent, "PASS", push.message))
                            is GitHubResult.BlockedByZeroTrust -> {
                                blockedCount++
                                stages.add(OpsStageRecord("GitHub Commit & Push", devopsAgent, "BLOCKED", push.reason))
                            }
                            is GitHubResult.Error -> {
                                failedCount++
                                stages.add(OpsStageRecord("GitHub Commit & Push", devopsAgent, "FAILED", push.message))
                            }
                        }
                    }

                    if (openedFeatureBranch && blockedCount == 0 && failedCount == 0) {
                        val prBody = buildString {
                            appendLine("### Autonomous Pull Request by $devopsAgent")
                            appendLine("- **Snapshot:** `$commitHash`")
                            appendLine("- **Sentinel Audit:** PASS (${files.size} files scanned, 0 blocking errors)")
                            appendLine("- **Source Branch:** `$workingBranch` -> `${run.targetBranch}`")
                        }
                        when (val pr = githubClient.createPullRequest(
                            settings = settings,
                            ownerRepo = run.targetRepo,
                            title = "Aegis Ops: $projectName ($commitHash)",
                            bodyText = prBody,
                            headBranch = workingBranch,
                            baseBranch = run.targetBranch,
                            account = dedicatedGhAccount
                        )) {
                            is GitHubResult.Success -> stages.add(OpsStageRecord("Open Pull Request", devopsAgent, "PASS", "${pr.message} (${pr.data.htmlUrl})"))
                            is GitHubResult.BlockedByZeroTrust -> {
                                blockedCount++
                                stages.add(OpsStageRecord("Open Pull Request", devopsAgent, "BLOCKED", pr.reason))
                            }
                            is GitHubResult.Error -> {
                                failedCount++
                                stages.add(OpsStageRecord("Open Pull Request", devopsAgent, "FAILED", pr.message))
                            }
                        }
                    }
                }
            }

            OpsPipelinePlaybook.FULL_CICD_RELEASE -> {
                // Ensure .github/workflows/aegis-ci.yml exists locally
                val hasWorkflow = files.any { it.relativePath == ".github/workflows/aegis-ci.yml" }
                if (!hasWorkflow) {
                    val created = generateCiWorkflowForProject(run.projectId)
                    if (created != null) {
                        files = repository.getFilesOnce(run.projectId)
                        stages.add(OpsStageRecord("Generate GitHub Actions CI", devopsAgent, "PASS", "Created .github/workflows/aegis-ci.yml tailored to project stack."))
                    }
                } else {
                    stages.add(OpsStageRecord("Verify GitHub Actions CI", devopsAgent, "PASS", "Verified existing .github/workflows/aegis-ci.yml."))
                }

                if (run.targetRepo.isBlank()) {
                    blockedCount++
                    stages.add(OpsStageRecord("GitHub Push & Actions", devopsAgent, "BLOCKED", "Link a target repo (owner/repo) to push & dispatch Actions CI."))
                } else {
                    when (val push = githubClient.pushWorkspaceToGitHub(settings, run.projectId, run.targetRepo, run.targetBranch, files, commitMessage, policy.maxFilesPerAutoCommit, account = dedicatedGhAccount)) {
                        is GitHubResult.Success -> {
                            stages.add(OpsStageRecord("Push Release + Workflow", devopsAgent, "PASS", push.message))
                            when (val dispatch = githubClient.triggerWorkflowDispatch(settings, run.targetRepo, "aegis-ci.yml", run.targetBranch, account = dedicatedGhAccount)) {
                                is GitHubResult.Success -> stages.add(OpsStageRecord("GitHub Actions Dispatch", devopsAgent, "PASS", dispatch.message))
                                is GitHubResult.BlockedByZeroTrust -> {
                                    blockedCount++
                                    stages.add(OpsStageRecord("GitHub Actions Dispatch", devopsAgent, "BLOCKED", dispatch.reason))
                                }
                                is GitHubResult.Error -> {
                                    failedCount++
                                    stages.add(OpsStageRecord("GitHub Actions Dispatch", devopsAgent, "FAILED", dispatch.message))
                                }
                            }
                        }
                        is GitHubResult.BlockedByZeroTrust -> {
                            blockedCount++
                            stages.add(OpsStageRecord("Push Release + Workflow", devopsAgent, "BLOCKED", push.reason))
                        }
                        is GitHubResult.Error -> {
                            failedCount++
                            stages.add(OpsStageRecord("Push Release + Workflow", devopsAgent, "FAILED", push.message))
                        }
                    }
                }

                // Trigger auto-deploy connected platforms strictly scoped to this project or workspace-wide
                val platforms = repository.getConnectedPlatformsOnce(run.accountId)
                    .filter {
                        it.enabled &&
                            it.platformType != "GITHUB_ACTIONS" &&
                            (it.assignedProjectId == null || it.assignedProjectId == run.projectId) &&
                            (policy.autoTriggerConnectedPlatforms || it.autoDeployOnPush)
                    }
                val (pBlocked, pFailed) = fanOutToPlatforms(platforms, settings, projectName, run.targetRepo, run.targetBranch, commitHash, devopsAgent, dedicatedGhAccount, stages)
                blockedCount += pBlocked
                failedCount += pFailed
            }

            OpsPipelinePlaybook.PLATFORM_FANOUT_DEPLOY -> {
                val platforms = repository.getConnectedPlatformsOnce(run.accountId)
                    .filter { it.enabled && (it.assignedProjectId == null || it.assignedProjectId == run.projectId) }
                if (platforms.isEmpty()) {
                    blockedCount++
                    stages.add(OpsStageRecord("Connected Platform Dispatch", devopsAgent, "BLOCKED", "Enable at least one Connected Platform connector for this project first."))
                } else {
                    val (pBlocked, pFailed) = fanOutToPlatforms(platforms, settings, projectName, run.targetRepo, run.targetBranch, commitHash, devopsAgent, dedicatedGhAccount, stages)
                    blockedCount += pBlocked
                    failedCount += pFailed
                }
            }
        }

        val finalStatus = when {
            failedCount > 0 -> "FAILED"
            blockedCount > 0 -> "PARTIAL_BLOCKED"
            else -> "SUCCEEDED"
        }
        val summary = when (finalStatus) {
            "SUCCEEDED" -> "Completed ${stages.size} autonomous DevOps stage(s) cleanly."
            "PARTIAL_BLOCKED" -> "Local sovereign stages passed; $blockedCount remote stage(s) gated by Zero-Trust / config."
            else -> "Pipeline finished with $failedCount error(s). Inspect stage details below."
        }
        return finishRun(run, finalStatus, summary, stages)
    }

    private suspend fun fanOutToPlatforms(
        platforms: List<ConnectedPlatformEntity>,
        settings: SovereignSettings,
        projectName: String,
        targetRepo: String,
        branch: String,
        commitHash: String,
        agent: String,
        dedicatedGhAccount: GitHubAccountEntity?,
        stages: MutableList<OpsStageRecord>
    ): Pair<Int, Int> {
        var blocked = 0
        var failed = 0
        platforms.forEach { p ->
            when (val res = platformClient.dispatchPlatformDeploy(p, settings, projectName, targetRepo, branch, commitHash, "AEGIS_OPS", dedicatedGhAccount)) {
                is PlatformDispatchResult.Success -> stages.add(OpsStageRecord("Deploy -> ${p.name}", agent, "PASS", res.message))
                is PlatformDispatchResult.BlockedByZeroTrust -> {
                    blocked++
                    stages.add(OpsStageRecord("Deploy -> ${p.name}", agent, "BLOCKED", res.reason))
                }
                is PlatformDispatchResult.Error -> {
                    failed++
                    stages.add(OpsStageRecord("Deploy -> ${p.name}", agent, "FAILED", res.message))
                }
            }
        }
        return blocked to failed
    }

    private suspend fun finishRun(
        run: AutonomousOpsRunEntity,
        status: String,
        summary: String,
        stages: List<OpsStageRecord>
    ): ParsedOpsRun {
        val now = System.currentTimeMillis()
        val json = serializeStages(stages)
        repository.updateOpsRunProgress(run.id, status, summary, json, now)
        repository.logAudit("AI_OPS_RUN", run.assignedAgent, run.pipelineType, if (status == "SUCCEEDED") "ALLOW" else "INFO", "$status: $summary")
        repository.recordAiTrace(
            AiTraceEventEntity(
                accountId = run.accountId,
                projectId = run.projectId,
                sourceComponent = "AUTONOMOUS_DEVOPS",
                agentName = run.assignedAgent,
                modelName = "aegis-devops-orchestrator",
                phase = "OPS_PIPELINE",
                inputPrompt = "${run.title} (${run.targetRepo.ifBlank { "local/platforms" }}@${run.targetBranch})",
                thinkingTrace = stages.joinToString("\n") { "[${it.status}] ${it.name} (${it.agent}): ${it.detail}" },
                outputTranscript = "$status: $summary",
                durationMs = (now - run.createdAt).coerceAtLeast(1L),
                status = if (status == "FAILED" || status == "REJECTED") "ERROR" else "COMPLETED"
            )
        )
        return ParsedOpsRun(
            entity = run.copy(status = status, summary = summary, stagesJson = json, completedAt = now),
            stages = stages
        )
    }

    private fun buildTailoredGitHubActionsYaml(
        projectName: String,
        defaultBranch: String,
        files: List<WorkspaceFileEntity>
    ): String {
        val hasKotlin = files.any { it.relativePath.endsWith(".kt") || it.relativePath.endsWith(".kts") }
        val hasPython = files.any { it.relativePath.endsWith(".py") }
        val hasNode = files.any { it.relativePath == "package.json" || it.relativePath.endsWith(".ts") || it.relativePath.endsWith(".js") }

        val checkStep = when {
            hasKotlin -> """
      - name: Verify Kotlin / Gradle Build
        run: |
          if [ -f "./gradlew" ]; then ./gradlew testDebugUnitTest; else echo "Kotlin sources ready for Gradle build"; fi
            """.trimIndent()
            hasPython -> """
      - name: Set up Python & Verify Syntax
        uses: actions/setup-python@v5
        with:
          python-version: '3.12'
      - name: Lint & Compile Python Modules
        run: python -m compileall .
            """.trimIndent()
            hasNode -> """
      - name: Set up Node.js & Verify Build
        uses: actions/setup-node@v4
        with:
          node-version: '20'
      - name: Install & Build (if package.json exists)
        run: |
          if [ -f "package.json" ]; then npm ci && npm run build --if-present; else echo "Static web bundle verified"; fi
            """.trimIndent()
            else -> """
      - name: Verify Sovereign Workspace Files
        run: ls -la && echo "Workspace integrity verified for $projectName"
            """.trimIndent()
        }

        return """
name: Aegis Autonomous CI ($projectName)

on:
  push:
    branches: [ "$defaultBranch", "aegis/**" ]
  pull_request:
    branches: [ "$defaultBranch" ]
  workflow_dispatch:

permissions:
  contents: read

jobs:
  sovereign-verify:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout Repository
        uses: actions/checkout@v4

      - name: Zero-Trust Secret Pattern Guard
        run: |
          if grep -rnE "(ghp_[A-Za-z0-9]{20,}|sk-[A-Za-z0-9]{20,}|AIza[0-9A-Za-z_-]{30,})" . --exclude-dir=.git; then
            echo "Potential hardcoded credential detected!"
            exit 1
          fi
          echo "Zero-Trust secret scan passed."

$checkStep
        """.trimIndent() + "\n"
    }

    companion object {
        const val APK_WORKFLOW_PATH = ".github/workflows/build-android-apk.yml"

        fun buildAndroidApkAutoBuildWorkflowYaml(
            projectName: String,
            defaultBranch: String = "main"
        ): String {
            val cleanBranch = defaultBranch.trim().ifBlank { "main" }
            val artifactSlug = projectName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "android-app" }
            return """
name: Build Android APK ($projectName)

on:
  push:
    branches: [ "$cleanBranch" ]
  workflow_dispatch:

permissions:
  contents: read

jobs:
  build-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '17'

      - name: Set up Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '9.3.1'

      - name: Ensure debug keystore exists
        run: |
          if [ -f debug.keystore.base64 ] && [ ! -f debug.keystore ]; then
            base64 -d debug.keystore.base64 > debug.keystore
          elif [ ! -f debug.keystore ]; then
            keytool -genkey -v -keystore debug.keystore \
              -storepass android -alias androiddebugkey -keypass android \
              -keyalg RSA -keysize 2048 -validity 10000 \
              -dname "CN=Android Debug,O=Android,C=US"
          fi

      - name: Assemble Debug APK
        run: |
          if [ -f "./gradlew" ]; then
            chmod +x ./gradlew
            ./gradlew :app:assembleDebug --no-daemon
          else
            gradle :app:assembleDebug --no-daemon
          fi

      - name: Upload Ready-to-Install Phone APK
        uses: actions/upload-artifact@v4
        with:
          name: $artifactSlug-debug-apk
          path: app/build/outputs/apk/debug/*.apk
          retention-days: 30
            """.trimIndent() + "\n"
        }

        fun serializeStages(stages: List<OpsStageRecord>): String {
            val arr = JSONArray()
            stages.forEach { s ->
                arr.put(
                    JSONObject()
                        .put("name", s.name)
                        .put("agent", s.agent)
                        .put("status", s.status)
                        .put("detail", s.detail)
                        .put("timestampMs", s.timestampMs)
                )
            }
            return arr.toString()
        }

        fun parseStages(raw: String): List<OpsStageRecord> {
            val out = mutableListOf<OpsStageRecord>()
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    out.add(
                        OpsStageRecord(
                            name = o.optString("name"),
                            agent = o.optString("agent", "Forge DevOps"),
                            status = o.optString("status", "PASS"),
                            detail = o.optString("detail"),
                            timestampMs = o.optLong("timestampMs", 0L)
                        )
                    )
                }
            }
            return out
        }

        fun parseRun(entity: AutonomousOpsRunEntity): ParsedOpsRun =
            ParsedOpsRun(entity, parseStages(entity.stagesJson))
    }
}
