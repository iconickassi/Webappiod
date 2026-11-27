package com.example.data.repository

import com.example.data.local.AgentRunEntity
import com.example.data.local.AiOpsPolicyEntity
import com.example.data.local.AiTraceEventEntity
import com.example.data.local.AutonomousOpsRunEntity
import com.example.data.local.BackupExportRecordEntity
import com.example.data.local.ConnectedPlatformEntity
import com.example.data.local.EnterpriseAccountEntity
import com.example.data.local.FileSandboxManager
import com.example.data.local.GitHubAccountEntity
import com.example.data.local.LocalRuntimeAssetEntity
import com.example.data.local.OperatorChatMessageEntity
import com.example.data.local.SecurityAuditEntity
import com.example.data.local.SovereignIdeDatabase
import com.example.data.local.WorkforceAgentEntity
import com.example.data.local.WorkspaceFileEntity
import com.example.data.local.WorkspaceProjectEntity
import com.example.data.local.WorkspaceSnapshotEntity
import com.example.engine.security.ZeroTrustGuard
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class SovereignIdeRepository(
    private val db: SovereignIdeDatabase,
    val sandbox: FileSandboxManager
) {
    private val accountDao = db.accountDao()
    private val workforceDao = db.workforceDao()
    private val operatorChatDao = db.operatorChatDao()
    private val projectDao = db.projectDao()
    private val fileDao = db.fileDao()
    private val snapshotDao = db.snapshotDao()
    private val agentRunDao = db.agentRunDao()
    private val auditDao = db.auditDao()
    private val aiOpsPolicyDao = db.aiOpsPolicyDao()
    private val connectedPlatformDao = db.connectedPlatformDao()
    private val gitHubAccountDao = db.gitHubAccountDao()
    private val autonomousOpsRunDao = db.autonomousOpsRunDao()
    private val runtimeAssetDao = db.localRuntimeAssetDao()
    private val aiTraceDao = db.aiTraceEventDao()
    private val backupExportDao = db.backupExportRecordDao()

    // --- Enterprise Accounts ---
    fun observeAccounts(): Flow<List<EnterpriseAccountEntity>> = accountDao.observeAccounts()
    suspend fun getAccountsOnce(): List<EnterpriseAccountEntity> = accountDao.getAllAccountsOnce()
    suspend fun getAccountById(accountId: Long): EnterpriseAccountEntity? = accountDao.getAccountById(accountId)

    suspend fun createAccount(orgName: String, handle: String, tierLabel: String): Long {
        val cleanName = orgName.trim().ifBlank { "Sovereign Org" }.take(44)
        val slug = handle.trim().lowercase().replace(Regex("[^a-z0-9-]"), "").ifBlank {
            cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(20)
        }
        val ns = "ns_${slug}_${System.currentTimeMillis().toString(36).takeLast(4)}"
        val id = accountDao.insertAccount(
            EnterpriseAccountEntity(
                orgName = cleanName,
                handle = slug,
                tierLabel = tierLabel,
                isolationNamespace = ns
            )
        )
        seedDefaultWorkforceForAccount(id)
        seedDefaultOpsForAccount(id)
        createProject(
            accountId = id,
            name = "$cleanName Starter App",
            description = "Isolated enterprise web workspace provisioned for $cleanName.",
            templateType = "WEB_APP"
        )
        logAudit("SANDBOX", "ENTERPRISE_ADMIN", cleanName, "ALLOW", "Provisioned isolated enterprise account ($ns)")
        return id
    }

    suspend fun deleteAccount(accountId: Long) {
        val projects = projectDao.getProjectsForAccountOnce(accountId)
        projects.forEach { sandbox.deleteProjectSandbox(it.id) }
        accountDao.deleteAccountById(accountId)
        logAudit("SANDBOX", "ENTERPRISE_ADMIN", "account#$accountId", "INFO", "Purged isolated account & sandboxes")
    }

    // --- Workforce Agents ---
    fun observeWorkforce(accountId: Long): Flow<List<WorkforceAgentEntity>> = workforceDao.observeWorkforce(accountId)
    suspend fun getWorkforceOnce(accountId: Long): List<WorkforceAgentEntity> = workforceDao.getWorkforceOnce(accountId)

    suspend fun upsertWorkforceAgent(agent: WorkforceAgentEntity): Long {
        val id = workforceDao.upsertAgent(agent)
        logAudit("AGENT_WORKFORCE", "ENTERPRISE_ADMIN", agent.name, "ALLOW", "Updated specialist agent (${agent.role})")
        return id
    }

    suspend fun deleteWorkforceAgent(agentId: Long) {
        workforceDao.deleteAgentById(agentId)
    }

    private suspend fun seedDefaultWorkforceForAccount(accountId: Long) {
        val defaults = listOf(
            WorkforceAgentEntity(
                accountId = accountId,
                name = "Aegis Primary Operator",
                role = "PRIMARY_OPERATOR",
                directive = "User-facing commander that breaks natural-language goals into multi-file builds, delegates to specialist agents, and auto-ships working apps.",
                autonomyLevel = "AUTO_CODE",
                accentHex = "#10E89A",
                enabled = true
            ),
            WorkforceAgentEntity(
                accountId = accountId,
                name = "Nova UI Builder",
                role = "UI_BUILDER",
                directive = "Crafts responsive v0-grade web apps, interactive dashboards, and design-system layouts with zero CDN dependencies.",
                autonomyLevel = "AUTO_CODE",
                accentHex = "#38BDF8",
                enabled = true
            ),
            WorkforceAgentEntity(
                accountId = accountId,
                name = "Atlas Systems Architect",
                role = "ARCHITECT",
                directive = "Designs polyglot architectures (Kotlin, Python, TypeScript, Go, Rust) and generates desktop handoff blueprints.",
                autonomyLevel = "AUTO_CODE",
                accentHex = "#A78BFA",
                enabled = true
            ),
            WorkforceAgentEntity(
                accountId = accountId,
                name = "Sentinel Security Auditor",
                role = "SECURITY_AUDITOR",
                directive = "Verifies CSP headers, eliminates XSS sinks, scans for hardcoded secrets, and enforces zero-trust path confinement.",
                autonomyLevel = "AUTO_CODE",
                accentHex = "#F59E0B",
                enabled = true
            ),
            WorkforceAgentEntity(
                accountId = accountId,
                name = "Forge GitHub DevOps",
                role = "DEVOPS_GITHUB",
                directive = "Prepares clean commits, GitHub sync metadata, CI workflows, and portable ZIP handoff bundles.",
                autonomyLevel = "AUTO_CODE",
                accentHex = "#F472B6",
                enabled = true
            )
        )
        defaults.forEach { workforceDao.upsertAgent(it) }
    }

    // --- AI Management & Autonomous DevOps ---
    fun observeAiOpsPolicy(accountId: Long): Flow<AiOpsPolicyEntity?> = aiOpsPolicyDao.observePolicy(accountId)

    suspend fun getOrCreateAiOpsPolicy(accountId: Long): AiOpsPolicyEntity {
        val existing = aiOpsPolicyDao.getPolicyOnce(accountId)
        if (existing != null) return existing
        val created = AiOpsPolicyEntity(accountId = accountId)
        val id = aiOpsPolicyDao.upsertPolicy(created)
        return created.copy(id = id)
    }

    suspend fun saveAiOpsPolicy(policy: AiOpsPolicyEntity) {
        aiOpsPolicyDao.upsertPolicy(policy.copy(updatedAt = System.currentTimeMillis()))
        logAudit(
            category = "AI_OPS_POLICY",
            actor = "OPS_ADMIN",
            target = "account#${policy.accountId}",
            verdict = "ALLOW",
            details = "Autonomy=${policy.autonomyMode}, AuditGate=${policy.requireSecurityAuditGate}, PRProtect=${policy.enforcePrForProtectedBranches}"
        )
    }

    fun observeConnectedPlatforms(accountId: Long): Flow<List<ConnectedPlatformEntity>> =
        connectedPlatformDao.observePlatforms(accountId)

    suspend fun getConnectedPlatformsOnce(accountId: Long): List<ConnectedPlatformEntity> =
        connectedPlatformDao.getPlatformsOnce(accountId)

    suspend fun getConnectedPlatformById(platformId: Long): ConnectedPlatformEntity? =
        connectedPlatformDao.getPlatformById(platformId)

    suspend fun upsertConnectedPlatform(platform: ConnectedPlatformEntity): Long {
        val id = connectedPlatformDao.upsertPlatform(platform)
        logAudit(
            category = "PLATFORM_OPS",
            actor = "OPS_ADMIN",
            target = "${platform.platformType}:${platform.name}",
            verdict = "ALLOW",
            details = "Saved platform connector (enabled=${platform.enabled}, env=${platform.environmentLabel})"
        )
        return id
    }

    suspend fun updateConnectedPlatformStatus(platformId: Long, status: String, message: String) {
        connectedPlatformDao.updatePlatformStatus(platformId, status, message)
    }

    suspend fun deleteConnectedPlatform(platformId: Long) {
        connectedPlatformDao.deletePlatformById(platformId)
        logAudit("PLATFORM_OPS", "OPS_ADMIN", "platform#$platformId", "INFO", "Removed connected platform connector")
    }

    fun observeOpsRunsForProject(projectId: Long): Flow<List<AutonomousOpsRunEntity>> =
        autonomousOpsRunDao.observeRunsForProject(projectId)

    fun observeOpsRunsForAccount(accountId: Long): Flow<List<AutonomousOpsRunEntity>> =
        autonomousOpsRunDao.observeRunsForAccount(accountId)

    suspend fun getOpsRunsForAccountOnce(accountId: Long): List<AutonomousOpsRunEntity> =
        autonomousOpsRunDao.getRunsForAccountOnce(accountId)

    suspend fun getOpsRunById(runId: Long): AutonomousOpsRunEntity? =
        autonomousOpsRunDao.getRunById(runId)

    suspend fun upsertOpsRun(run: AutonomousOpsRunEntity): Long =
        autonomousOpsRunDao.upsertRun(run)

    suspend fun updateOpsRunProgress(runId: Long, status: String, summary: String, stagesJson: String, completedAt: Long) {
        autonomousOpsRunDao.updateRunProgress(runId, status, summary, stagesJson, completedAt)
    }

    suspend fun clearOpsRunsForProject(projectId: Long) {
        autonomousOpsRunDao.clearRunsForProject(projectId)
    }

    private suspend fun seedDefaultOpsForAccount(accountId: Long) {
        if (aiOpsPolicyDao.getPolicyOnce(accountId) == null) {
            aiOpsPolicyDao.upsertPolicy(AiOpsPolicyEntity(accountId = accountId))
        }
        // Zero-Trust Clean Slate: NEVER pre-seed third-party platforms (Vercel, Cloudflare, GitHub, etc.).
        // Users explicitly add only the integrations and GitHub accounts they authorize.
    }

    // --- Multi-Account GitHub Credential Vault & Per-Project Dedicated Assignment ---
    fun observeGitHubAccounts(enterpriseAccountId: Long): Flow<List<GitHubAccountEntity>> =
        gitHubAccountDao.observeGitHubAccounts(enterpriseAccountId)

    suspend fun getGitHubAccountsOnce(enterpriseAccountId: Long): List<GitHubAccountEntity> =
        gitHubAccountDao.getGitHubAccountsOnce(enterpriseAccountId)

    suspend fun getGitHubAccountById(githubAccountId: Long): GitHubAccountEntity? =
        gitHubAccountDao.getGitHubAccountById(githubAccountId)

    suspend fun upsertGitHubAccount(account: GitHubAccountEntity): Long {
        val id = gitHubAccountDao.upsertGitHubAccount(account)
        logAudit(
            category = "GITHUB_VAULT",
            actor = "IDE_USER",
            target = account.label,
            verdict = "ALLOW",
            details = "Saved GitHub account '${account.label}' (egress=${account.allowEgress})"
        )
        return id
    }

    suspend fun updateGitHubAccountVerification(githubAccountId: Long, login: String, status: String, message: String) {
        gitHubAccountDao.updateVerificationStatus(githubAccountId, login, status, message)
    }

    suspend fun deleteGitHubAccount(githubAccountId: Long) {
        // Clear any project bindings pointing to this deleted GitHub account
        val allProjects = projectDao.getAllProjectsOnce()
        allProjects.filter { it.assignedGithubAccountId == githubAccountId }.forEach { p ->
            projectDao.updateAssignedGithubAccount(p.id, null)
        }
        gitHubAccountDao.deleteGitHubAccountById(githubAccountId)
        logAudit("GITHUB_VAULT", "IDE_USER", "gh_account#$githubAccountId", "INFO", "Removed GitHub account and detached project bindings")
    }

    suspend fun assignGitHubAccountToProject(projectId: Long, githubAccountId: Long?, actor: String = "IDE_USER") {
        projectDao.updateAssignedGithubAccount(projectId, githubAccountId)
        val gh = githubAccountId?.let { gitHubAccountDao.getGitHubAccountById(it) }
        logAudit(
            category = "GITHUB_BIND",
            actor = actor,
            target = "project#$projectId",
            verdict = "ALLOW",
            details = if (gh != null) "Assigned dedicated GitHub account '${gh.label}' (@${gh.verifiedLogin.ifBlank { gh.username.ifBlank { "unverified" } }})"
            else "Detached GitHub account (project is now local-only)"
        )
    }

    /**
     * Resolves the strictly authorized GitHub account for a project.
     * 1) If an explicit instructionHint names a GitHub account label/username/login, matches that account.
     * 2) Otherwise returns ONLY the project's dedicated assignedGithubAccountId (never leaks another project's credentials).
     */
    suspend fun resolveGitHubAccountForProject(
        enterpriseAccountId: Long,
        projectId: Long,
        instructionHint: String? = null
    ): GitHubAccountEntity? {
        val accounts = gitHubAccountDao.getGitHubAccountsOnce(enterpriseAccountId)
        if (!instructionHint.isNullOrBlank()) {
            val lower = instructionHint.lowercase()
            val matched = accounts.firstOrNull { acc ->
                val keys = listOf(acc.label, acc.username, acc.verifiedLogin, acc.defaultOwner)
                    .map { it.trim().lowercase() }
                    .filter { it.length >= 2 }
                keys.any { k -> lower.contains(k) || lower.contains("@$k") }
            }
            if (matched != null) return matched
        }
        val project = projectDao.getProjectById(projectId) ?: return null
        val assignedId = project.assignedGithubAccountId ?: return null
        return accounts.firstOrNull { it.id == assignedId } ?: gitHubAccountDao.getGitHubAccountById(assignedId)
    }

    // --- Local Runtime Assets (.gguf, .py, scripts) ---
    fun observeRuntimeAssets(accountId: Long): Flow<List<LocalRuntimeAssetEntity>> =
        runtimeAssetDao.observeAssets(accountId)

    suspend fun getRuntimeAssetsOnce(accountId: Long): List<LocalRuntimeAssetEntity> =
        runtimeAssetDao.getAssetsOnce(accountId)

    suspend fun upsertRuntimeAsset(asset: LocalRuntimeAssetEntity): Long =
        runtimeAssetDao.upsertAsset(asset)

    suspend fun activateGgufModel(accountId: Long, assetId: Long): LocalRuntimeAssetEntity? {
        runtimeAssetDao.deactivateAllGgufModels(accountId)
        runtimeAssetDao.setAssetActive(assetId, true)
        val asset = runtimeAssetDao.getAssetById(assetId)
        if (asset != null) {
            logAudit("RUNTIME_GGUF", "AI_SETTINGS", asset.fileName, "ALLOW", "Activated local GGUF model (${asset.metadataSummary})")
        }
        return asset
    }

    suspend fun toggleRuntimeAssetActive(assetId: Long, active: Boolean) {
        runtimeAssetDao.setAssetActive(assetId, active)
    }

    suspend fun deleteRuntimeAsset(assetId: Long) {
        runtimeAssetDao.deleteAssetById(assetId)
        logAudit("RUNTIME_ASSET", "AI_SETTINGS", "asset#$assetId", "INFO", "Removed local runtime asset")
    }

    // --- Unified Behind-the-Scenes AI Thinking, Monitoring & Tracing Ledger ---
    fun observeAllAiTraces(): Flow<List<AiTraceEventEntity>> = aiTraceDao.observeAllTraces()

    fun observeAiTracesForAccount(accountId: Long): Flow<List<AiTraceEventEntity>> =
        aiTraceDao.observeTracesForAccount(accountId)

    suspend fun getRecentAiTracesOnce(): List<AiTraceEventEntity> = aiTraceDao.getRecentTracesOnce()

    suspend fun getAiTracesForAccountOnce(accountId: Long): List<AiTraceEventEntity> =
        aiTraceDao.getTracesForAccountOnce(accountId)

    suspend fun recordAiTrace(event: AiTraceEventEntity): Long = aiTraceDao.insertTrace(event)

    suspend fun clearAiTraces() = aiTraceDao.clearAllTraces()

    // --- 6-Hour Auto Backup & Transcript Export Records ---
    fun observeBackupExports(): Flow<List<BackupExportRecordEntity>> = backupExportDao.observeBackupRecords()

    suspend fun getBackupExportsOnce(): List<BackupExportRecordEntity> = backupExportDao.getBackupRecordsOnce()

    suspend fun recordBackupExport(record: BackupExportRecordEntity): Long = backupExportDao.insertRecord(record)

    // --- Operator Chat ---
    fun observeOperatorChat(projectId: Long): Flow<List<OperatorChatMessageEntity>> =
        operatorChatDao.observeChatForProject(projectId)

    suspend fun getOperatorMessagesOnce(projectId: Long): List<OperatorChatMessageEntity> =
        operatorChatDao.getChatForProjectOnce(projectId)

    suspend fun insertOperatorMessage(msg: OperatorChatMessageEntity): Long =
        operatorChatDao.insertMessage(msg)

    suspend fun updateOperatorPatchStatus(messageId: Long, status: String) =
        operatorChatDao.updatePatchStatus(messageId, status)

    // --- Projects & Files ---
    fun observeProjectsForAccount(accountId: Long): Flow<List<WorkspaceProjectEntity>> =
        projectDao.observeProjectsForAccount(accountId)

    fun observeFiles(projectId: Long): Flow<List<WorkspaceFileEntity>> =
        fileDao.observeFilesForProject(projectId)

    fun observeSnapshots(projectId: Long): Flow<List<WorkspaceSnapshotEntity>> =
        snapshotDao.observeSnapshots(projectId)

    fun observeAuditLogs(): Flow<List<SecurityAuditEntity>> = auditDao.observeAuditLogs()

    suspend fun getProjectsForAccountOnce(accountId: Long): List<WorkspaceProjectEntity> =
        projectDao.getProjectsForAccountOnce(accountId)

    suspend fun getProjectById(projectId: Long): WorkspaceProjectEntity? =
        projectDao.getProjectById(projectId)

    suspend fun linkGithubRepo(projectId: Long, repo: String, branch: String) {
        projectDao.updateGithubLink(projectId, repo.trim(), branch.trim().ifBlank { "main" })
    }

    suspend fun getFilesOnce(projectId: Long): List<WorkspaceFileEntity> =
        fileDao.getFilesForProjectOnce(projectId)

    suspend fun getFileByPath(projectId: Long, relativePath: String): WorkspaceFileEntity? {
        val clean = ZeroTrustGuard.sanitizeRelativePath(relativePath) ?: return null
        return fileDao.getFileByPath(projectId, clean)
    }

    suspend fun logAudit(
        category: String,
        actor: String,
        target: String,
        verdict: String,
        details: String
    ) {
        auditDao.insertLog(
            SecurityAuditEntity(
                category = category,
                actor = actor,
                target = target,
                verdict = verdict,
                details = details
            )
        )
    }

    suspend fun clearAuditLogs() = auditDao.clearLogs()

    suspend fun saveFile(
        projectId: Long,
        relativePath: String,
        content: String,
        actor: String = "IDE_EDITOR"
    ): WorkspaceFileEntity {
        val cleanPath = ZeroTrustGuard.sanitizeRelativePath(relativePath)
            ?: throw SecurityException("Unsafe relative file path rejected: $relativePath")
        val hash = sandbox.writeFileToSandbox(projectId, cleanPath, content)
        val existing = fileDao.getFileByPath(projectId, cleanPath)
        val now = System.currentTimeMillis()
        val entity = WorkspaceFileEntity(
            id = existing?.id ?: 0,
            projectId = projectId,
            relativePath = cleanPath,
            language = FileSandboxManager.detectLanguage(cleanPath),
            content = content,
            sha256 = hash,
            updatedAt = now
        )
        val newId = fileDao.upsertFile(entity)
        projectDao.touchProject(projectId, now)
        if (actor != "SEED") {
            logAudit(
                category = "SANDBOX",
                actor = actor,
                target = cleanPath,
                verdict = "ALLOW",
                details = "Saved (${content.length} chars, SHA-256 ${hash.take(12)})"
            )
        }
        return entity.copy(id = if (entity.id == 0L) newId else entity.id)
    }

    suspend fun deleteFile(projectId: Long, relativePath: String, actor: String = "IDE_EDITOR") {
        val cleanPath = ZeroTrustGuard.sanitizeRelativePath(relativePath) ?: return
        sandbox.deleteFileFromSandbox(projectId, cleanPath)
        fileDao.deleteFileByPath(projectId, cleanPath)
        projectDao.touchProject(projectId)
        logAudit("SANDBOX", actor, cleanPath, "INFO", "Deleted file from local workspace sandbox")
    }

    suspend fun createProject(
        accountId: Long,
        name: String,
        description: String,
        templateType: String
    ): Long {
        val cleanName = name.trim().ifBlank { "Sovereign Project" }.take(48)
        val cleanDesc = description.trim().ifBlank { "Local zero-trust workspace" }.take(160)
        val projectId = projectDao.insertProject(
            WorkspaceProjectEntity(
                accountId = accountId,
                name = cleanName,
                description = cleanDesc,
                templateType = templateType
            )
        )
        val starterFiles = buildTemplateFiles(cleanName, templateType)
        starterFiles.forEach { (path, content) ->
            saveFile(projectId, path, content, actor = "SEED")
        }
        createSnapshot(projectId, "Initial sovereign scaffold ($templateType)", actor = "SYSTEM")
        insertOperatorMessage(
            OperatorChatMessageEntity(
                accountId = accountId,
                projectId = projectId,
                senderRole = "OPERATOR",
                text = "Primary Operator online for **$cleanName**. Tell me what to build, upload specs/files with the paperclip button, or request a desktop handoff package — I coordinate your specialist workforce and write all files directly.",
                providerLabel = "Aegis Primary Operator",
                previewReady = templateType == "WEB_APP"
            )
        )
        logAudit("SANDBOX", "IDE_USER", cleanName, "ALLOW", "Created project in account#$accountId ($templateType)")
        return projectId
    }

    suspend fun deleteProject(projectId: Long) {
        val project = projectDao.getProjectById(projectId) ?: return
        sandbox.deleteProjectSandbox(projectId)
        projectDao.deleteProjectById(projectId)
        logAudit("SANDBOX", "IDE_USER", project.name, "INFO", "Purged project and local sandbox files")
    }

    suspend fun createSnapshot(
        projectId: Long,
        message: String,
        actor: String = "IDE_USER"
    ): WorkspaceSnapshotEntity {
        val files = fileDao.getFilesForProjectOnce(projectId)
        val arr = JSONArray()
        val combinedHashInput = StringBuilder()
        files.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("path", f.relativePath)
                    put("content", f.content)
                    put("sha256", f.sha256)
                }
            )
            combinedHashInput.append(f.relativePath).append(':').append(f.sha256).append('\n')
        }
        val commitHash = FileSandboxManager.sha256Hex(combinedHashInput.toString() + System.currentTimeMillis()).take(16)
        val snapshot = WorkspaceSnapshotEntity(
            projectId = projectId,
            message = message.trim().ifBlank { "Local snapshot" },
            commitHash = commitHash,
            fileCount = files.size,
            filesJson = arr.toString()
        )
        val id = snapshotDao.insertSnapshot(snapshot)
        logAudit(
            category = "SNAPSHOT",
            actor = actor,
            target = "commit:$commitHash",
            verdict = "ALLOW",
            details = "${snapshot.message} (${files.size} files)"
        )
        return snapshot.copy(id = id)
    }

    suspend fun restoreSnapshot(snapshotId: Long): Int {
        val snap = snapshotDao.getSnapshotById(snapshotId) ?: return 0
        val arr = JSONArray(snap.filesJson)
        val currentFiles = fileDao.getFilesForProjectOnce(snap.projectId)
        currentFiles.forEach { sandbox.deleteFileFromSandbox(snap.projectId, it.relativePath) }
        fileDao.deleteAllFilesForProject(snap.projectId)
        var restored = 0
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            saveFile(snap.projectId, obj.getString("path"), obj.getString("content"), actor = "SNAPSHOT_RESTORE")
            restored++
        }
        logAudit("SNAPSHOT", "IDE_USER", "restore:${snap.commitHash}", "ALLOW", "Restored $restored files")
        return restored
    }

    suspend fun recordAgentRun(run: AgentRunEntity): Long = agentRunDao.insertRun(run)
    suspend fun updateAgentRunStatus(runId: Long, status: String) = agentRunDao.updateStatus(runId, status)

    /**
     * Seeds 2 strictly isolated Enterprise Accounts + 5-agent workforce each + starter projects on first boot.
     */
    suspend fun ensureEnterpriseSeedData(): Long {
        val existing = accountDao.getAllAccountsOnce()
        if (existing.isNotEmpty()) return existing.first().id

        val personalId = accountDao.insertAccount(
            EnterpriseAccountEntity(
                orgName = "Personal Sovereign Lab",
                handle = "sovereign-personal",
                tierLabel = "SOVEREIGN_PERSONAL",
                isolationNamespace = "ns_personal_core"
            )
        )
        seedDefaultWorkforceForAccount(personalId)
        seedDefaultOpsForAccount(personalId)
        createProject(
            accountId = personalId,
            name = "Aegis Command Web App",
            description = "v0-ready zero-trust web application with live mobile/desktop preview and instant Operator iteration.",
            templateType = "WEB_APP"
        )
        createProject(
            accountId = personalId,
            name = "Polyglot Core Service",
            description = "Desktop-grade Kotlin & JSON architecture module ready for GitHub push or laptop handoff.",
            templateType = "KOTLIN_ANDROID"
        )

        val enterpriseId = accountDao.insertAccount(
            EnterpriseAccountEntity(
                orgName = "Client Delivery Enterprise",
                handle = "client-delivery",
                tierLabel = "ENTERPRISE_PROD",
                isolationNamespace = "ns_enterprise_prod"
            )
        )
        seedDefaultWorkforceForAccount(enterpriseId)
        seedDefaultOpsForAccount(enterpriseId)
        createProject(
            accountId = enterpriseId,
            name = "Enterprise Ops Portal",
            description = "Isolated client delivery workspace with independent files, agents, and handoff history.",
            templateType = "WEB_APP"
        )

        logAudit(
            category = "SANDBOX",
            actor = "AEGIS_BOOT",
            target = "enterprise_vault",
            verdict = "ALLOW",
            details = "Seeded 2 isolated enterprise accounts, 10 workforce agents, and local sandboxes."
        )
        return personalId
    }

    private fun buildTemplateFiles(projectName: String, templateType: String): Map<String, String> {
        return when (templateType) {
            "WEB_APP" -> mapOf(
                "index.html" to """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <meta http-equiv="Content-Security-Policy" content="default-src 'self' 'unsafe-inline'; connect-src 'none';" />
  <title>$projectName</title>
  <link rel="stylesheet" href="styles.css" />
</head>
<body>
  <main class="shell">
    <header class="hero">
      <span class="badge">AEGIS SOVEREIGN STUDIO</span>
      <h1>$projectName</h1>
      <p>Zero-trust air-gapped web app built &amp; previewed directly on your Samsung phone.</p>
    </header>
    <section class="grid">
      <article class="card">
        <h3>Local SHA-256 Digest</h3>
        <input id="seedInput" type="text" value="aegis-enterprise-handoff" placeholder="Enter payload..." />
        <button id="hashBtn">Compute Digest</button>
        <code id="hashOutput">Ready...</code>
      </article>
      <article class="card">
        <h3>Deployment Readiness</h3>
        <div class="metric" id="counterValue">100%</div>
        <button id="pulseBtn">Run Health Check</button>
      </article>
    </section>
  </main>
  <script src="app.js"></script>
</body>
</html>
                """.trimIndent(),
                "styles.css" to """
:root {
  --bg: #07090d;
  --surface: #111824;
  --border: #233247;
  --emerald: #10e89a;
  --cyan: #38bdf8;
  --ink: #ebf2fa;
  --muted: #8ea3ba;
}
* { box-sizing: border-box; }
body { margin: 0; padding: 20px; background: radial-gradient(circle at top right, #0a2420 0%, var(--bg) 55%); color: var(--ink); font-family: system-ui, sans-serif; }
.shell { max-width: 760px; margin: 0 auto; }
.badge { display: inline-block; padding: 4px 10px; border-radius: 999px; background: rgba(16,232,154,.14); border: 1px solid rgba(16,232,154,.4); color: var(--emerald); font-size: 11px; font-weight: 700; letter-spacing: .08em; }
.hero h1 { margin: 12px 0 6px; font-size: 26px; }
.hero p { margin: 0 0 20px; color: var(--muted); }
.grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 14px; }
.card { background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 16px; }
input { width: 100%; padding: 10px; border-radius: 8px; border: 1px solid var(--border); background: #080c12; color: var(--ink); margin-bottom: 10px; }
button { width: 100%; padding: 10px 14px; border-radius: 8px; border: none; background: var(--emerald); color: #032216; font-weight: 700; cursor: pointer; }
code { display: block; margin-top: 12px; padding: 10px; border-radius: 8px; background: #080c12; color: var(--cyan); word-break: break-all; font-size: 12px; }
.metric { font-size: 38px; font-weight: 800; color: var(--emerald); margin: 8px 0 12px; }
                """.trimIndent(),
                "app.js" to """
let checks = 1;
async function sha256Hex(input) {
  if (window.crypto && window.crypto.subtle) {
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input));
    return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
  }
  let h = 0x811c9dc5;
  for (let i = 0; i < input.length; i++) { h ^= input.charCodeAt(i); h = Math.imul(h, 0x01000193); }
  return ("00000000" + (h >>> 0).toString(16)).slice(-8);
}
document.getElementById("hashBtn")?.addEventListener("click", async () => {
  const hash = await sha256Hex(document.getElementById("seedInput").value || "");
  document.getElementById("hashOutput").textContent = hash;
});
document.getElementById("pulseBtn")?.addEventListener("click", () => {
  checks += 1;
  document.getElementById("counterValue").textContent = "PASS #" + checks;
});
                """.trimIndent(),
                "README.md" to "# $projectName\n\nCommand the Primary Operator in chat to build features, upload files, preview live, or push to GitHub.\n"
            )
            "KOTLIN_ANDROID" -> mapOf(
                "src/SovereignVault.kt" to """
package sovereign.core

import java.security.MessageDigest
import java.security.SecureRandom

class SovereignVault {
    private val rng = SecureRandom()
    private val entries = linkedMapOf<String, String>()

    fun issueEphemeralToken(bytes: Int = 32): String {
        val buf = ByteArray(bytes)
        rng.nextBytes(buf)
        return buf.joinToString("") { "%02x".format(it) }
    }

    fun sealRecord(key: String, payload: String): String {
        require(key.isNotBlank()) { "Record key must not be blank" }
        val digest = sha256(payload)
        entries[key] = digest
        return digest
    }

    fun verifyRecord(key: String, payload: String): Boolean {
        val stored = entries[key] ?: return false
        return MessageDigest.isEqual(stored.toByteArray(), sha256(payload).toByteArray())
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
}
                """.trimIndent(),
                "README.md" to "# $projectName\n\nPolyglot core service ready for Operator iteration and desktop handoff.\n"
            )
            "PYTHON_AGENT" -> mapOf(
                "main.py" to """
\"\"\"$projectName — Sovereign Python Automation Pipeline.\"\"\"
import hashlib
import json
from pathlib import Path

def compute_manifest(root: Path) -> dict:
    return {str(p.relative_to(root)): hashlib.sha256(p.read_bytes()).hexdigest() for p in sorted(root.rglob("*")) if p.is_file()}

if __name__ == "__main__":
    print(json.dumps(compute_manifest(Path(".")), indent=2))
                """.trimIndent()
            )
            else -> mapOf("README.md" to "# $projectName\n\nWorkspace ready for your Primary Operator.\n")
        }
    }
}
