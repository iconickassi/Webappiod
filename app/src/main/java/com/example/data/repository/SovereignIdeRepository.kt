package com.example.data.repository

import com.example.data.local.AgentCommandLogEntity
import com.example.data.local.AgentRunEntity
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
import com.example.data.local.OmaChatMessageEntity
import com.example.data.local.OmaMemoryEntity
import com.example.data.local.OmaNotificationEntity
import com.example.data.local.OperatorChatMessageEntity
import com.example.data.local.ProjectBoilerplateTemplateEntity
import com.example.data.local.SecurityAuditEntity
import com.example.data.local.SovereignIdeDatabase
import com.example.data.local.WorkforceAgentEntity
import com.example.data.local.WorkspaceFileEntity
import com.example.data.local.WorkspaceProjectEntity
import com.example.data.local.WorkspaceSnapshotEntity
import com.example.data.local.WorkspaceTaskEntity
import com.example.engine.security.SovereignCryptoVault
import com.example.engine.security.ZeroTrustGuard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class LedgerVerificationReport(
    val totalEntries: Int,
    val isIntact: Boolean,
    val headHash: String,
    val brokenAtSequence: Long? = null,
    val verifiedAt: Long = System.currentTimeMillis()
)

data class LedgerStorageMetrics(
    val totalEntries: Int,
    val estimatedBytes: Long,
    val softLimitEntries: Int,
    val softLimitBytes: Long,
    val usageRatio: Float,
    val isNearLimit: Boolean,
    val isOverLimit: Boolean,
    val oldestTimestampMs: Long? = null,
    val newestTimestampMs: Long? = null
)

data class LedgerMaintenanceResult(
    val archivedCount: Int,
    val prunedCount: Int,
    val remainingCount: Int,
    val archiveSha256: String,
    val checkpointHash: String,
    val summary: String
)

data class BoilerplateFileSpec(
    val path: String,
    val content: String
)

data class ParsedBoilerplateTemplate(
    val entity: ProjectBoilerplateTemplateEntity,
    val folders: List<String>,
    val files: List<BoilerplateFileSpec>
)

data class PlatformSaveReport(
    val savedAtMs: Long,
    val flushedDirtyFile: String?,
    val syncedProjectCount: Int,
    val verifiedFileCount: Int,
    val snapshotCommitHash: String?,
    val memoryCount: Int,
    val taskCount: Int,
    val templateCount: Int,
    val ledgerIntact: Boolean,
    val durationMs: Long,
    val summary: String
)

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
    private val cryptoLedgerDao = db.cryptoAuditLedgerDao()
    private val taskDao = db.workspaceTaskDao()
    private val boilerplateTemplateDao = db.boilerplateTemplateDao()
    private val omaMemoryDao = db.omaMemoryDao()
    private val omaChatDao = db.omaChatDao()
    private val omaNotificationDao = db.omaNotificationDao()
    private val agentCommandLogDao = db.agentCommandLogDao()
    private val agentStatusLogDao = db.agentStatusLogDao()
    private val ledgerMutex = Mutex()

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
        ensureBuiltInBoilerplateTemplates(id)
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
        val sealedToken = if (platform.apiToken.isBlank()) ""
        else SovereignCryptoVault.encryptToken(platform.apiToken)
        val sealedPlatform = platform.copy(apiToken = sealedToken)
        val id = connectedPlatformDao.upsertPlatform(sealedPlatform)
        logAudit(
            category = "PLATFORM_OPS",
            actor = "OPS_ADMIN",
            target = "${sealedPlatform.platformType}:${sealedPlatform.name}",
            verdict = "ALLOW",
            details = "Saved platform connector (enabled=${sealedPlatform.enabled}, env=${sealedPlatform.environmentLabel}, token=${SovereignCryptoVault.tokenProtectionBadge(sealedToken)})"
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
        val encryptedToken = if (account.personalAccessToken.isBlank()) ""
        else SovereignCryptoVault.encryptToken(account.personalAccessToken)
        val sealedAccount = account.copy(
            personalAccessToken = encryptedToken,
            apiBaseUrl = account.apiBaseUrl.trim().ifBlank { defaultApiBaseForProvider(account.providerType) }
        )
        val id = gitHubAccountDao.upsertGitHubAccount(sealedAccount)
        logAudit(
            category = "GIT_VAULT",
            actor = "IDE_USER",
            target = "${sealedAccount.providerType}:${sealedAccount.label}",
            verdict = "ALLOW",
            details = "Saved ${sealedAccount.providerType} account '${sealedAccount.label}' (${SovereignCryptoVault.tokenProtectionBadge(encryptedToken)}, egress=${sealedAccount.allowEgress})"
        )
        appendCryptoAudit(
            eventType = "GIT_CREDENTIAL",
            actor = "IDE_USER",
            target = "${sealedAccount.providerType}:${sealedAccount.label}",
            verdict = "ALLOW",
            payloadSummary = "Saved encrypted Git provider account '${sealedAccount.label}' (${sealedAccount.apiBaseUrl}, egress=${sealedAccount.allowEgress})",
            accountId = sealedAccount.enterpriseAccountId
        )
        return id
    }

    /**
     * Re-encrypts any legacy unencrypted Git provider or connected platform tokens using Android Keystore AES-256-GCM.
     */
    suspend fun reEncryptAllStoredTokens(enterpriseAccountId: Long): Int {
        var upgraded = 0
        gitHubAccountDao.getGitHubAccountsOnce(enterpriseAccountId).forEach { acc ->
            if (acc.personalAccessToken.isNotBlank() && !SovereignCryptoVault.isEncrypted(acc.personalAccessToken)) {
                gitHubAccountDao.upsertGitHubAccount(
                    acc.copy(personalAccessToken = SovereignCryptoVault.encryptToken(acc.personalAccessToken))
                )
                upgraded++
            }
        }
        connectedPlatformDao.getPlatformsOnce(enterpriseAccountId).forEach { plat ->
            if (plat.apiToken.isNotBlank() && !SovereignCryptoVault.isEncrypted(plat.apiToken)) {
                connectedPlatformDao.upsertPlatform(
                    plat.copy(apiToken = SovereignCryptoVault.encryptToken(plat.apiToken))
                )
                upgraded++
            }
        }
        appendCryptoAudit(
            eventType = "GIT_CREDENTIAL",
            actor = "VAULT_MAINTENANCE",
            target = "account#$enterpriseAccountId",
            verdict = "ALLOW",
            payloadSummary = "Verified AES-256-GCM keystore sealing across all Git & platform credentials ($upgraded upgraded)",
            accountId = enterpriseAccountId
        )
        return upgraded
    }

    private fun defaultApiBaseForProvider(providerType: String): String = when (providerType.uppercase()) {
        "GITLAB" -> "https://gitlab.com/api/v4"
        "BITBUCKET" -> "https://api.bitbucket.org/2.0"
        "GITEA", "FORGEJO" -> "https://codeberg.org/api/v1"
        else -> "https://api.github.com"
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

    suspend fun recordAiTrace(event: AiTraceEventEntity): Long {
        val id = aiTraceDao.insertTrace(event)
        appendCryptoAudit(
            eventType = if (event.sourceComponent == "LOCAL_LLM") "MODEL_INTERACTION" else "AGENT_ACTION",
            actor = event.agentName,
            target = "${event.sourceComponent}/${event.phase} (${event.modelName})",
            verdict = if (event.status == "COMPLETED") "ALLOW" else event.status,
            payloadSummary = event.outputTranscript.ifBlank { event.inputPrompt }.take(240),
            rawPayloadForHash = "${event.inputPrompt}|${event.thinkingTrace}|${event.outputTranscript}",
            accountId = event.accountId,
            projectId = event.projectId
        )
        return id
    }

    suspend fun clearAiTraces() = aiTraceDao.clearAllTraces()

    // --- Append-Only SHA-256 Hash-Chained Cryptographic Audit Ledger ---
    fun observeCryptoLedger(): Flow<List<CryptoAuditLedgerEntity>> = cryptoLedgerDao.observeLedger()

    fun observeCryptoLedgerCount(): Flow<Int> = cryptoLedgerDao.observeEntryCount()

    suspend fun getAllCryptoLedgerAsc(): List<CryptoAuditLedgerEntity> = cryptoLedgerDao.getAllOrderedAsc()

    suspend fun getCryptoLedgerStorageMetrics(
        softLimitEntries: Int = 500,
        softLimitBytes: Long = 1_048_576L
    ): LedgerStorageMetrics {
        val entries = cryptoLedgerDao.getAllOrderedAsc()
        val count = entries.size
        val bytes = cryptoLedgerDao.getEstimatedBytes()
        val entryRatio = count.toFloat() / softLimitEntries.coerceAtLeast(1).toFloat()
        val byteRatio = bytes.toFloat() / softLimitBytes.coerceAtLeast(1L).toFloat()
        val maxRatio = maxOf(entryRatio, byteRatio).coerceAtLeast(0f)
        return LedgerStorageMetrics(
            totalEntries = count,
            estimatedBytes = bytes,
            softLimitEntries = softLimitEntries,
            softLimitBytes = softLimitBytes,
            usageRatio = maxRatio.coerceAtMost(1f),
            isNearLimit = maxRatio >= 0.75f,
            isOverLimit = maxRatio >= 1.0f,
            oldestTimestampMs = entries.firstOrNull()?.timestamp,
            newestTimestampMs = entries.lastOrNull()?.timestamp
        )
    }

    /**
     * Packages selected cryptographic audit ledger blocks into a tamper-evident ZIP archive
     * containing `ledger_archive.json` and a human-readable `archive_receipt.txt`, returning
     * Pair(zipBytes, sha256HexOfZip).
     */
    fun buildCryptoLedgerArchiveZipBytes(
        entriesToArchive: List<CryptoAuditLedgerEntity>,
        reason: String
    ): Pair<ByteArray, String> {
        val root = JSONObject().apply {
            put("format", "aegis-crypto-audit-ledger-archive-v1")
            put("archivedAtMs", System.currentTimeMillis())
            put("reason", reason)
            put("entryCount", entriesToArchive.size)
            put("firstSequence", entriesToArchive.firstOrNull()?.sequenceNumber ?: 0L)
            put("lastSequence", entriesToArchive.lastOrNull()?.sequenceNumber ?: 0L)
            put("firstHash", entriesToArchive.firstOrNull()?.entryHash ?: SovereignCryptoVault.GENESIS_HASH)
            put("lastHash", entriesToArchive.lastOrNull()?.entryHash ?: SovereignCryptoVault.GENESIS_HASH)
            put(
                "entries",
                JSONArray().apply {
                    entriesToArchive.forEach { e ->
                        put(
                            JSONObject().apply {
                                put("sequenceNumber", e.sequenceNumber)
                                put("timestamp", e.timestamp)
                                put("accountId", e.accountId)
                                put("projectId", e.projectId)
                                put("eventType", e.eventType)
                                put("actor", e.actor)
                                put("target", e.target)
                                put("verdict", e.verdict)
                                put("payloadSummary", e.payloadSummary)
                                put("payloadSha256", e.payloadSha256)
                                put("previousEntryHash", e.previousEntryHash)
                                put("entryHash", e.entryHash)
                            }
                        )
                    }
                }
            )
        }
        val jsonText = root.toString(2)
        val jsonSha = SovereignCryptoVault.sha256Hex(jsonText)
        val receipt = buildString {
            appendLine("AEGIS SOVEREIGN IDE — CRYPTOGRAPHIC AUDIT LEDGER ARCHIVE RECEIPT")
            appendLine("================================================================")
            appendLine("Archived Entries : ${entriesToArchive.size}")
            appendLine("Sequence Range   : #${entriesToArchive.firstOrNull()?.sequenceNumber ?: 0} .. #${entriesToArchive.lastOrNull()?.sequenceNumber ?: 0}")
            appendLine("Prior Head Hash  : ${entriesToArchive.lastOrNull()?.entryHash ?: SovereignCryptoVault.GENESIS_HASH}")
            appendLine("JSON SHA-256     : $jsonSha")
            appendLine("Maintenance Note : $reason")
        }

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("ledger_archive.json"))
            zos.write(jsonText.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("archive_receipt.txt"))
            zos.write(receipt.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val bytes = baos.toByteArray()
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
        return bytes to digest
    }

    /**
     * Prunes historical blocks while retaining the newest `keepLatestCount` entries and re-anchoring
     * the chain onto a verifiable Sequence #1 LEDGER_CHECKPOINT block so SHA-256 integrity stays 100% intact.
     */
    suspend fun archiveAndPruneCryptoLedger(
        keepLatestCount: Int,
        archiveSha256: String,
        archiveLabel: String,
        actor: String = "VAULT_MAINTENANCE",
        accountId: Long = 0L
    ): LedgerMaintenanceResult = ledgerMutex.withLock {
        val all = cryptoLedgerDao.getAllOrderedAsc()
        val safeKeep = keepLatestCount.coerceAtLeast(0)
        if (all.size <= safeKeep) {
            val head = all.lastOrNull()?.entryHash ?: SovereignCryptoVault.GENESIS_HASH
            return@withLock LedgerMaintenanceResult(
                archivedCount = all.size,
                prunedCount = 0,
                remainingCount = all.size,
                archiveSha256 = archiveSha256,
                checkpointHash = head,
                summary = "Archived ${all.size} ledger block(s) (SHA-256 ${archiveSha256.take(12)}); no blocks exceeded retention threshold ($safeKeep)."
            )
        }

        val pruned = all.dropLast(safeKeep)
        val kept = all.takeLast(safeKeep)
        val priorCutoffHash = pruned.lastOrNull()?.entryHash ?: SovereignCryptoVault.GENESIS_HASH
        val ts = System.currentTimeMillis()
        val checkpointSummary = "Archived & pruned ${pruned.size} historical block(s) (#${pruned.first().sequenceNumber}..#${pruned.last().sequenceNumber}) -> $archiveLabel | archiveSHA=${archiveSha256.take(16)} | priorCutoff=${priorCutoffHash.take(16)}"
        val checkpointPayloadSha = SovereignCryptoVault.sha256Hex("$checkpointSummary|$archiveSha256|$priorCutoffHash")
        val checkpointHash = SovereignCryptoVault.computeLedgerEntryHash(
            sequenceNumber = 1L,
            timestamp = ts,
            accountId = accountId,
            projectId = 0L,
            eventType = "LEDGER_CHECKPOINT",
            actor = actor,
            target = "ledger_archive_prune",
            verdict = "ALLOW",
            payloadSha256 = checkpointPayloadSha,
            previousEntryHash = SovereignCryptoVault.GENESIS_HASH
        )

        val rebuilt = mutableListOf(
            CryptoAuditLedgerEntity(
                sequenceNumber = 1L,
                timestamp = ts,
                accountId = accountId,
                projectId = 0L,
                eventType = "LEDGER_CHECKPOINT",
                actor = actor,
                target = "ledger_archive_prune",
                verdict = "ALLOW",
                payloadSummary = checkpointSummary.take(300),
                payloadSha256 = checkpointPayloadSha,
                previousEntryHash = SovereignCryptoVault.GENESIS_HASH,
                entryHash = checkpointHash
            )
        )

        var prevHash = checkpointHash
        var seq = 2L
        kept.forEach { orig ->
            val nextHash = SovereignCryptoVault.computeLedgerEntryHash(
                sequenceNumber = seq,
                timestamp = orig.timestamp,
                accountId = orig.accountId,
                projectId = orig.projectId,
                eventType = orig.eventType,
                actor = orig.actor,
                target = orig.target,
                verdict = orig.verdict,
                payloadSha256 = orig.payloadSha256,
                previousEntryHash = prevHash
            )
            rebuilt.add(
                orig.copy(
                    id = 0,
                    sequenceNumber = seq,
                    previousEntryHash = prevHash,
                    entryHash = nextHash
                )
            )
            prevHash = nextHash
            seq++
        }

        cryptoLedgerDao.deleteAllEntries()
        cryptoLedgerDao.insertEntries(rebuilt)
        logAudit(
            category = "LEDGER_MAINTENANCE",
            actor = actor,
            target = archiveLabel,
            verdict = "ALLOW",
            details = "Archived & pruned ${pruned.size} historical block(s); retained ${kept.size} recent block(s) with intact SHA-256 checkpoint."
        )

        LedgerMaintenanceResult(
            archivedCount = pruned.size,
            prunedCount = pruned.size,
            remainingCount = rebuilt.size,
            archiveSha256 = archiveSha256,
            checkpointHash = checkpointHash,
            summary = "Archived & pruned ${pruned.size} historical block(s). Retained ${kept.size} recent block(s) + verified SHA-256 checkpoint."
        )
    }

    /**
     * Securely wipes all historical blocks from the local Room Cryptographic Audit Ledger
     * and seals a fresh Sequence #1 LEDGER_CHECKPOINT genesis block referencing the prior head hash.
     */
    suspend fun secureWipeCryptoLedger(
        archiveSha256: String?,
        clearSecurityAuditLogs: Boolean,
        clearAiTraces: Boolean,
        actor: String = "VAULT_MAINTENANCE",
        accountId: Long = 0L
    ): LedgerMaintenanceResult = ledgerMutex.withLock {
        val all = cryptoLedgerDao.getAllOrderedAsc()
        val wipedCount = all.size
        val priorHead = all.lastOrNull()?.entryHash ?: SovereignCryptoVault.GENESIS_HASH

        cryptoLedgerDao.deleteAllEntries()
        if (clearSecurityAuditLogs) auditDao.clearLogs()
        if (clearAiTraces) aiTraceDao.clearAllTraces()

        val ts = System.currentTimeMillis()
        val archiveNote = if (!archiveSha256.isNullOrBlank()) "archiveSHA=${archiveSha256.take(16)}" else "unarchived manual wipe"
        val summary = "Securely wiped $wipedCount historical ledger block(s) ($archiveNote, priorHead=${priorHead.take(16)}, tracesCleared=$clearAiTraces)"
        val payloadSha = SovereignCryptoVault.sha256Hex("$summary|$priorHead|${archiveSha256.orEmpty()}")
        val checkpointHash = SovereignCryptoVault.computeLedgerEntryHash(
            sequenceNumber = 1L,
            timestamp = ts,
            accountId = accountId,
            projectId = 0L,
            eventType = "LEDGER_CHECKPOINT",
            actor = actor,
            target = "ledger_secure_wipe",
            verdict = "ALLOW",
            payloadSha256 = payloadSha,
            previousEntryHash = SovereignCryptoVault.GENESIS_HASH
        )
        cryptoLedgerDao.insertEntry(
            CryptoAuditLedgerEntity(
                sequenceNumber = 1L,
                timestamp = ts,
                accountId = accountId,
                projectId = 0L,
                eventType = "LEDGER_CHECKPOINT",
                actor = actor,
                target = "ledger_secure_wipe",
                verdict = "ALLOW",
                payloadSummary = summary.take(300),
                payloadSha256 = payloadSha,
                previousEntryHash = SovereignCryptoVault.GENESIS_HASH,
                entryHash = checkpointHash
            )
        )
        logAudit("LEDGER_MAINTENANCE", actor, "crypto_audit_ledger", "ALLOW", summary)

        LedgerMaintenanceResult(
            archivedCount = if (!archiveSha256.isNullOrBlank()) wipedCount else 0,
            prunedCount = wipedCount,
            remainingCount = 1,
            archiveSha256 = archiveSha256.orEmpty(),
            checkpointHash = checkpointHash,
            summary = "Securely wiped $wipedCount historical block(s) and sealed new SHA-256 genesis checkpoint."
        )
    }

    suspend fun appendCryptoAudit(
        eventType: String,
        actor: String,
        target: String,
        verdict: String,
        payloadSummary: String,
        rawPayloadForHash: String = payloadSummary,
        accountId: Long = 0L,
        projectId: Long = 0L
    ): CryptoAuditLedgerEntity = ledgerMutex.withLock {
        val latest = cryptoLedgerDao.getLatestEntry()
        val seq = (latest?.sequenceNumber ?: 0L) + 1L
        val prevHash = latest?.entryHash ?: SovereignCryptoVault.GENESIS_HASH
        val ts = System.currentTimeMillis()
        val payloadSha = SovereignCryptoVault.sha256Hex(rawPayloadForHash)
        val entryHash = SovereignCryptoVault.computeLedgerEntryHash(
            sequenceNumber = seq,
            timestamp = ts,
            accountId = accountId,
            projectId = projectId,
            eventType = eventType,
            actor = actor,
            target = target,
            verdict = verdict,
            payloadSha256 = payloadSha,
            previousEntryHash = prevHash
        )
        val entry = CryptoAuditLedgerEntity(
            sequenceNumber = seq,
            timestamp = ts,
            accountId = accountId,
            projectId = projectId,
            eventType = eventType,
            actor = actor,
            target = target,
            verdict = verdict,
            payloadSummary = payloadSummary.take(300),
            payloadSha256 = payloadSha,
            previousEntryHash = prevHash,
            entryHash = entryHash
        )
        val id = cryptoLedgerDao.insertEntry(entry)
        entry.copy(id = id)
    }

    suspend fun verifyCryptoAuditLedgerIntegrity(): LedgerVerificationReport {
        val entries = cryptoLedgerDao.getAllOrderedAsc()
        if (entries.isEmpty()) {
            return LedgerVerificationReport(
                totalEntries = 0,
                isIntact = true,
                headHash = SovereignCryptoVault.GENESIS_HASH
            )
        }
        var expectedPrev = SovereignCryptoVault.GENESIS_HASH
        for (e in entries) {
            if (e.previousEntryHash != expectedPrev) {
                return LedgerVerificationReport(
                    totalEntries = entries.size,
                    isIntact = false,
                    headHash = entries.last().entryHash,
                    brokenAtSequence = e.sequenceNumber
                )
            }
            val recomputed = SovereignCryptoVault.computeLedgerEntryHash(
                sequenceNumber = e.sequenceNumber,
                timestamp = e.timestamp,
                accountId = e.accountId,
                projectId = e.projectId,
                eventType = e.eventType,
                actor = e.actor,
                target = e.target,
                verdict = e.verdict,
                payloadSha256 = e.payloadSha256,
                previousEntryHash = e.previousEntryHash
            )
            if (recomputed != e.entryHash) {
                return LedgerVerificationReport(
                    totalEntries = entries.size,
                    isIntact = false,
                    headHash = entries.last().entryHash,
                    brokenAtSequence = e.sequenceNumber
                )
            }
            expectedPrev = e.entryHash
        }
        return LedgerVerificationReport(
            totalEntries = entries.size,
            isIntact = true,
            headHash = entries.last().entryHash
        )
    }

    // --- Reusable Boilerplate Project Template System ---
    fun observeBoilerplateTemplates(accountId: Long): Flow<List<ParsedBoilerplateTemplate>> =
        boilerplateTemplateDao.observeTemplatesForAccount(accountId).map { list ->
            list.map(::parseBoilerplateTemplate)
        }

    suspend fun getBoilerplateTemplatesOnce(accountId: Long): List<ParsedBoilerplateTemplate> =
        boilerplateTemplateDao.getTemplatesForAccountOnce(accountId).map(::parseBoilerplateTemplate)

    suspend fun ensureBuiltInBoilerplateTemplates(accountId: Long) {
        val existing = boilerplateTemplateDao.getTemplatesForAccountOnce(accountId)
        if (existing.isNotEmpty()) return

        val defaults = listOf(
            buildTemplateEntity(
                accountId = accountId,
                name = "Zero-Trust Web App Stack",
                stackLabel = "WEB_STACK",
                description = "Strict CSP HTML/CSS/JS workspace with modular src/ folders and config manifest.",
                defaultCategory = "WEB_APP",
                defaultContainerProfile = "STRICT_SANDBOX",
                defaultVibeMode = "VIBE_BUILDER",
                folders = listOf("src/styles", "src/scripts", "config", "docs"),
                files = listOf(
                    BoilerplateFileSpec(
                        "index.html",
                        "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"UTF-8\" />\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" />\n  <meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'self' 'unsafe-inline'; connect-src 'none';\" />\n  <title>{{PROJECT_NAME}}</title>\n  <link rel=\"stylesheet\" href=\"src/styles/main.css\" />\n</head>\n<body>\n  <main class=\"app\">\n    <h1>{{PROJECT_NAME}}</h1>\n    <p>Provisioned from Zero-Trust Web App Stack boilerplate.</p>\n  </main>\n  <script src=\"src/scripts/app.js\"></script>\n</body>\n</html>\n"
                    ),
                    BoilerplateFileSpec(
                        "src/styles/main.css",
                        ":root { --bg: #070b12; --ink: #edf4ff; --accent: #10e89a; }\nbody { margin: 0; padding: 24px; background: var(--bg); color: var(--ink); font-family: system-ui, sans-serif; }\n.app { max-width: 780px; margin: 0 auto; }\n"
                    ),
                    BoilerplateFileSpec(
                        "src/scripts/app.js",
                        "console.log('{{PROJECT_SLUG}} booted cleanly in air-gapped preview');\n"
                    ),
                    BoilerplateFileSpec(
                        "config/project.json",
                        "{\n  \"name\": \"{{PROJECT_NAME}}\",\n  \"slug\": \"{{PROJECT_SLUG}}\",\n  \"stack\": \"WEB_STACK\",\n  \"csp\": \"strict-offline\"\n}\n"
                    ),
                    BoilerplateFileSpec(
                        "README.md",
                        "# {{PROJECT_NAME}}\n\nScaffolded from **Zero-Trust Web App Stack**.\n"
                    )
                ),
                isBuiltIn = true
            ),
            buildTemplateEntity(
                accountId = accountId,
                name = "Kotlin Clean Architecture Core",
                stackLabel = "KOTLIN_ANDROID",
                description = "Layered domain/data/service Kotlin layout with unit test folder and build config.",
                defaultCategory = "MOBILE_ANDROID",
                defaultContainerProfile = "STRICT_SANDBOX",
                defaultVibeMode = "ARCHITECT_DEEP",
                folders = listOf("src/main/kotlin/domain", "src/main/kotlin/data", "src/test/kotlin", "config"),
                files = listOf(
                    BoilerplateFileSpec(
                        "src/main/kotlin/domain/Models.kt",
                        "package com.sovereign.{{PROJECT_SLUG}}.domain\n\ndata class SovereignRecord(val id: String, val label: String, val createdAtMs: Long = System.currentTimeMillis())\n"
                    ),
                    BoilerplateFileSpec(
                        "src/main/kotlin/data/Repository.kt",
                        "package com.sovereign.{{PROJECT_SLUG}}.data\n\nimport com.sovereign.{{PROJECT_SLUG}}.domain.SovereignRecord\n\nclass InMemoryRepository {\n    private val store = linkedMapOf<String, SovereignRecord>()\n    fun save(record: SovereignRecord) { store[record.id] = record }\n    fun all(): List<SovereignRecord> = store.values.toList()\n}\n"
                    ),
                    BoilerplateFileSpec(
                        "src/test/kotlin/RepositoryTest.kt",
                        "// Add JVM / Robolectric unit tests for {{PROJECT_NAME}} here\n"
                    ),
                    BoilerplateFileSpec(
                        "config/stack.json",
                        "{\n  \"project\": \"{{PROJECT_NAME}}\",\n  \"stack\": \"KOTLIN_ANDROID\",\n  \"architecture\": \"clean-mvvm\"\n}\n"
                    ),
                    BoilerplateFileSpec("README.md", "# {{PROJECT_NAME}}\n\nKotlin Clean Architecture boilerplate.\n")
                ),
                isBuiltIn = true
            ),
            buildTemplateEntity(
                accountId = accountId,
                name = "Python FastAPI Service Stack",
                stackLabel = "PYTHON_FASTAPI",
                description = "Modular FastAPI app layout with routers, core config, pytest directory, and requirements.",
                defaultCategory = "BACKEND_API",
                defaultContainerProfile = "DEV_CONTAINER",
                defaultVibeMode = "PRODUCTION_ENGINEER",
                folders = listOf("app/routers", "app/core", "tests", "scripts"),
                files = listOf(
                    BoilerplateFileSpec(
                        "app/main.py",
                        "\"\"\"{{PROJECT_NAME}} — FastAPI Service Entrypoint.\"\"\"\nfrom app.core.config import SETTINGS\nfrom app.routers.health import health_check\n\nif __name__ == \"__main__\":\n    print(SETTINGS, health_check())\n"
                    ),
                    BoilerplateFileSpec(
                        "app/core/config.py",
                        "SETTINGS = {\n    \"service\": \"{{PROJECT_SLUG}}\",\n    \"zero_trust\": True,\n    \"env\": \"local\",\n}\n"
                    ),
                    BoilerplateFileSpec(
                        "app/routers/health.py",
                        "def health_check() -> dict:\n    return {\"status\": \"ok\", \"service\": \"{{PROJECT_SLUG}}\"}\n"
                    ),
                    BoilerplateFileSpec("tests/test_health.py", "from app.routers.health import health_check\n\ndef test_ok():\n    assert health_check()[\"status\"] == \"ok\"\n"),
                    BoilerplateFileSpec("requirements.txt", "fastapi>=0.115.0\nuvicorn>=0.30.0\npytest>=8.0.0\n"),
                    BoilerplateFileSpec("README.md", "# {{PROJECT_NAME}}\n\nPython FastAPI modular backend boilerplate.\n")
                ),
                isBuiltIn = true
            ),
            buildTemplateEntity(
                accountId = accountId,
                name = "TypeScript & React SPA Stack",
                stackLabel = "TYPESCRIPT_REACT",
                description = "Typed React/Vite folder hierarchy with components, hooks, styles, and strict tsconfig.",
                defaultCategory = "WEB_APP",
                defaultContainerProfile = "DEV_CONTAINER",
                defaultVibeMode = "VIBE_BUILDER",
                folders = listOf("src/components", "src/hooks", "src/styles", "public"),
                files = listOf(
                    BoilerplateFileSpec(
                        "package.json",
                        "{\n  \"name\": \"{{PROJECT_SLUG}}\",\n  \"private\": true,\n  \"version\": \"0.1.0\",\n  \"type\": \"module\",\n  \"scripts\": {\n    \"dev\": \"vite\",\n    \"build\": \"tsc && vite build\"\n  }\n}\n"
                    ),
                    BoilerplateFileSpec(
                        "tsconfig.json",
                        "{\n  \"compilerOptions\": {\n    \"target\": \"ES2022\",\n    \"module\": \"ESNext\",\n    \"strict\": true,\n    \"jsx\": \"react-jsx\"\n  }\n}\n"
                    ),
                    BoilerplateFileSpec(
                        "src/App.tsx",
                        "export function App() {\n  return (\n    <main>\n      <h1>{{PROJECT_NAME}}</h1>\n      <p>TypeScript + React boilerplate ready.</p>\n    </main>\n  );\n}\n"
                    ),
                    BoilerplateFileSpec("src/styles/tokens.css", ":root { --surface: #0c111b; --primary: #10e89a; }\n"),
                    BoilerplateFileSpec("README.md", "# {{PROJECT_NAME}}\n\nTypeScript & React SPA boilerplate.\n")
                ),
                isBuiltIn = true
            )
        )
        defaults.forEach { boilerplateTemplateDao.upsertTemplate(it) }
    }

    suspend fun saveBoilerplateTemplate(
        accountId: Long,
        existingId: Long = 0L,
        name: String,
        stackLabel: String,
        description: String,
        defaultCategory: String,
        defaultContainerProfile: String,
        defaultVibeMode: String,
        rawFolders: List<String>,
        rawFiles: List<BoilerplateFileSpec>
    ): Long {
        val sanitizedFolders = rawFolders
            .mapNotNull { ZeroTrustGuard.sanitizeRelativePath(it.trim().trim('/')) }
            .distinct()
        val sanitizedFiles = rawFiles
            .mapNotNull { spec ->
                val cleanPath = ZeroTrustGuard.sanitizeRelativePath(spec.path) ?: return@mapNotNull null
                BoilerplateFileSpec(cleanPath, spec.content)
            }
            .distinctBy { it.path }

        val entity = buildTemplateEntity(
            id = existingId,
            accountId = accountId,
            name = name.trim().ifBlank { "Custom Stack Template" }.take(64),
            stackLabel = stackLabel.trim().uppercase(Locale.US).ifBlank { "CUSTOM" },
            description = description.trim().take(240),
            defaultCategory = defaultCategory,
            defaultContainerProfile = defaultContainerProfile,
            defaultVibeMode = defaultVibeMode,
            folders = sanitizedFolders,
            files = sanitizedFiles,
            isBuiltIn = false
        )
        val savedId = boilerplateTemplateDao.upsertTemplate(entity)
        appendCryptoAudit(
            eventType = "SECURITY_GATE",
            actor = "IDE_USER",
            target = "template:${entity.name}",
            verdict = "ALLOW",
            payloadSummary = "Saved boilerplate template '${entity.name}' (${entity.stackLabel}, ${sanitizedFolders.size} folders, ${sanitizedFiles.size} files)",
            accountId = accountId
        )
        return savedId
    }

    suspend fun saveProjectAsBoilerplateTemplate(
        projectId: Long,
        templateName: String,
        stackLabel: String,
        description: String
    ): Long? {
        val project = projectDao.getProjectById(projectId) ?: return null
        val files = fileDao.getFilesForProjectOnce(projectId)
        val folders = files
            .mapNotNull { f -> f.relativePath.substringBeforeLast('/', "").takeIf { it.isNotBlank() } }
            .distinct()
            .sorted()
        val specs = files.map { f ->
            val templatized = f.content.replace(project.name, "{{PROJECT_NAME}}")
            BoilerplateFileSpec(f.relativePath, templatized)
        }
        return saveBoilerplateTemplate(
            accountId = project.accountId,
            name = templateName.trim().ifBlank { "${project.name} Blueprint" },
            stackLabel = stackLabel.trim().uppercase(Locale.US).ifBlank { project.templateType },
            description = description.trim().ifBlank { "Captured from '${project.name}' (${files.size} files)" },
            defaultCategory = project.category,
            defaultContainerProfile = project.containerProfile,
            defaultVibeMode = project.vibeMode,
            rawFolders = folders,
            rawFiles = specs
        )
    }

    suspend fun deleteBoilerplateTemplate(templateId: Long) {
        boilerplateTemplateDao.deleteTemplateById(templateId)
        logAudit("TEMPLATE", "IDE_USER", "template#$templateId", "INFO", "Deleted boilerplate project template")
    }

    suspend fun createProjectFromBoilerplateTemplate(
        accountId: Long,
        name: String,
        description: String,
        templateId: Long,
        categoryOverride: String? = null,
        containerOverride: String? = null,
        vibeOverride: String? = null,
        tagsCsv: String = ""
    ): Long? {
        val rawTemplate = boilerplateTemplateDao.getTemplateById(templateId) ?: return null
        val parsed = parseBoilerplateTemplate(rawTemplate)
        val cleanName = name.trim().ifBlank { "${rawTemplate.name} Project" }.take(48)
        val cleanDesc = description.trim().ifBlank { rawTemplate.description.ifBlank { "Created from ${rawTemplate.name}" } }.take(160)
        val slug = cleanName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "sovereign_app" }

        val category = categoryOverride?.takeIf { it.isNotBlank() } ?: rawTemplate.defaultCategory
        val container = containerOverride?.takeIf { it.isNotBlank() } ?: rawTemplate.defaultContainerProfile
        val vibe = vibeOverride?.takeIf { it.isNotBlank() } ?: rawTemplate.defaultVibeMode

        val projectId = projectDao.insertProject(
            WorkspaceProjectEntity(
                accountId = accountId,
                name = cleanName,
                description = cleanDesc,
                templateType = rawTemplate.stackLabel,
                category = category,
                containerProfile = container,
                vibeMode = vibe,
                tagsCsv = tagsCsv.trim()
            )
        )

        val createdPaths = mutableSetOf<String>()
        parsed.files.forEach { spec ->
            val safePath = ZeroTrustGuard.sanitizeRelativePath(spec.path) ?: return@forEach
            val rendered = spec.content
                .replace("{{PROJECT_NAME}}", cleanName)
                .replace("{{PROJECT_SLUG}}", slug)
            saveFile(projectId, safePath, rendered, actor = "SEED")
            createdPaths.add(safePath)
        }
        // Preserve empty folders explicitly defined in the boilerplate via .gitkeep markers
        parsed.folders.forEach { folder ->
            val cleanFolder = ZeroTrustGuard.sanitizeRelativePath(folder.trim('/')) ?: return@forEach
            val hasFileInFolder = createdPaths.any { it.startsWith("$cleanFolder/") }
            if (!hasFileInFolder) {
                saveFile(projectId, "$cleanFolder/.gitkeep", "", actor = "SEED")
            }
        }
        if (createdPaths.isEmpty()) {
            saveFile(projectId, "README.md", "# $cleanName\n\nProvisioned from template '${rawTemplate.name}'.\n", actor = "SEED")
        }

        createSnapshot(projectId, "Initial boilerplate scaffold (${rawTemplate.name})", actor = "SYSTEM")
        insertOperatorMessage(
            OperatorChatMessageEntity(
                accountId = accountId,
                projectId = projectId,
                senderRole = "OPERATOR",
                text = "Primary Operator online for **$cleanName** scaffolded from reusable blueprint **${rawTemplate.name}** (`${rawTemplate.stackLabel}` · ${parsed.folders.size} folders · ${parsed.files.size} starter files).",
                providerLabel = "Aegis Primary Operator",
                previewReady = createdPaths.any { it.endsWith(".html", ignoreCase = true) }
            )
        )
        logAudit("SANDBOX", "IDE_USER", cleanName, "ALLOW", "Created project from boilerplate '${rawTemplate.name}' (${rawTemplate.stackLabel})")
        appendCryptoAudit(
            eventType = "SECURITY_GATE",
            actor = "IDE_USER",
            target = cleanName,
            verdict = "ALLOW",
            payloadSummary = "Provisioned workspace '$cleanName' from boilerplate template '${rawTemplate.name}' (${rawTemplate.stackLabel})",
            accountId = accountId,
            projectId = projectId
        )
        return projectId
    }

    private fun buildTemplateEntity(
        id: Long = 0L,
        accountId: Long,
        name: String,
        stackLabel: String,
        description: String,
        defaultCategory: String,
        defaultContainerProfile: String,
        defaultVibeMode: String,
        folders: List<String>,
        files: List<BoilerplateFileSpec>,
        isBuiltIn: Boolean
    ): ProjectBoilerplateTemplateEntity {
        val foldersArr = JSONArray().apply { folders.forEach { put(it) } }
        val filesArr = JSONArray().apply {
            files.forEach { f ->
                put(JSONObject().put("path", f.path).put("content", f.content))
            }
        }
        return ProjectBoilerplateTemplateEntity(
            id = id,
            accountId = accountId,
            name = name,
            stackLabel = stackLabel,
            description = description,
            defaultCategory = defaultCategory,
            defaultContainerProfile = defaultContainerProfile,
            defaultVibeMode = defaultVibeMode,
            foldersJson = foldersArr.toString(),
            filesJson = filesArr.toString(),
            isBuiltIn = isBuiltIn,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun parseBoilerplateTemplate(entity: ProjectBoilerplateTemplateEntity): ParsedBoilerplateTemplate {
        val folders = runCatching {
            val arr = JSONArray(entity.foldersJson)
            (0 until arr.length()).mapNotNull { idx -> arr.optString(idx).takeIf { it.isNotBlank() } }
        }.getOrDefault(emptyList())
        val files = runCatching {
            val arr = JSONArray(entity.filesJson)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val path = obj.optString("path").trim()
                if (path.isBlank()) null else BoilerplateFileSpec(path, obj.optString("content"))
            }
        }.getOrDefault(emptyList())
        return ParsedBoilerplateTemplate(entity = entity, folders = folders, files = files)
    }

    // --- Containerized Project Tasks ---
    fun observeTasksForProject(projectId: Long): Flow<List<WorkspaceTaskEntity>> =
        taskDao.observeTasksForProject(projectId)

    fun observeTasksForAccount(accountId: Long): Flow<List<WorkspaceTaskEntity>> =
        taskDao.observeTasksForAccount(accountId)

    suspend fun getTasksForProjectOnce(projectId: Long): List<WorkspaceTaskEntity> =
        taskDao.getTasksForProjectOnce(projectId)

    suspend fun getTaskById(taskId: Long): WorkspaceTaskEntity? =
        taskDao.getTaskById(taskId)

    suspend fun upsertTask(task: WorkspaceTaskEntity): Long {
        val id = taskDao.upsertTask(task.copy(updatedAt = System.currentTimeMillis()))
        appendCryptoAudit(
            eventType = "AGENT_ACTION",
            actor = "TASK_BOARD",
            target = task.title,
            verdict = "ALLOW",
            payloadSummary = "Task [${task.category}/${task.priority}] -> ${task.status} (${task.assignedAgentName})",
            accountId = task.accountId,
            projectId = task.projectId
        )
        return id
    }

    suspend fun updateTaskStatus(taskId: Long, status: String) {
        taskDao.updateTaskStatus(taskId, status)
    }

    suspend fun deleteTask(taskId: Long) {
        taskDao.deleteTaskById(taskId)
    }

    // --- OMa Persistent Cross-Session Memory ---
    fun observeOmaMemories(accountId: Long): Flow<List<OmaMemoryEntity>> =
        omaMemoryDao.observeMemories(accountId)

    suspend fun getOmaMemoriesOnce(accountId: Long): List<OmaMemoryEntity> =
        omaMemoryDao.getMemoriesOnce(accountId)

    suspend fun saveOmaMemory(
        accountId: Long,
        existingId: Long = 0L,
        category: String,
        key: String,
        value: String,
        pinned: Boolean = false,
        source: String = "USER_COMMAND"
    ): Long {
        val cleanKey = key.trim().ifBlank { "Operational Directive" }.take(72)
        val cleanVal = value.trim().take(600)
        val cleanCat = category.trim().uppercase(Locale.US).ifBlank { "PREFERENCE" }
        val existing = if (existingId == 0L) {
            omaMemoryDao.getMemoriesOnce(accountId)
                .firstOrNull { it.memoryKey.equals(cleanKey, ignoreCase = true) }
        } else null
        val entity = OmaMemoryEntity(
            id = if (existingId != 0L) existingId else (existing?.id ?: 0L),
            accountId = accountId,
            category = cleanCat,
            memoryKey = cleanKey,
            memoryValue = cleanVal,
            pinned = pinned || (existing?.pinned == true),
            source = source,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        val savedId = omaMemoryDao.upsertMemory(entity)
        appendCryptoAudit(
            eventType = "AGENT_ACTION",
            actor = "OMA_MEMORY",
            target = "$cleanCat:$cleanKey",
            verdict = "ALLOW",
            payloadSummary = "Persisted OMa memory [$cleanCat] '$cleanKey' -> ${cleanVal.take(140)}",
            accountId = accountId
        )
        return savedId
    }

    suspend fun toggleOmaMemoryPinned(memoryId: Long, pinned: Boolean) {
        omaMemoryDao.setPinned(memoryId, pinned)
    }

    suspend fun deleteOmaMemory(memoryId: Long) {
        omaMemoryDao.deleteMemoryById(memoryId)
    }

    // --- OMa Executive Command Chat ---
    fun observeOmaChat(accountId: Long): Flow<List<OmaChatMessageEntity>> =
        omaChatDao.observeChat(accountId)

    suspend fun getRecentOmaChatOnce(accountId: Long): List<OmaChatMessageEntity> =
        omaChatDao.getRecentChatOnce(accountId)

    suspend fun insertOmaChatMessage(message: OmaChatMessageEntity): Long =
        omaChatDao.insertMessage(message)

    suspend fun clearOmaChat(accountId: Long) {
        omaChatDao.clearChatForAccount(accountId)
    }

    // --- Unified Notification Center ---
    fun observeNotifications(): Flow<List<OmaNotificationEntity>> =
        omaNotificationDao.observeNotifications()

    fun observeUnreadNotificationCount(): Flow<Int> =
        omaNotificationDao.observeUnreadCount()

    suspend fun getNotificationsOnce(): List<OmaNotificationEntity> =
        omaNotificationDao.getNotificationsOnce()

    suspend fun insertNotification(notification: OmaNotificationEntity): Long =
        omaNotificationDao.insertNotification(notification)

    suspend fun markNotificationRead(notificationId: Long) {
        omaNotificationDao.markRead(notificationId)
    }

    suspend fun markAllNotificationsRead() {
        omaNotificationDao.markAllRead()
    }

    suspend fun deleteNotification(notificationId: Long) {
        omaNotificationDao.deleteById(notificationId)
    }

    suspend fun clearAllNotifications() {
        omaNotificationDao.clearAll()
    }

    // --- Auditable Agent Command Log ---
    fun observeAgentCommandLogs(accountId: Long): Flow<List<AgentCommandLogEntity>> =
        agentCommandLogDao.observeCommandLogs(accountId)

    suspend fun getAgentCommandLogsOnce(accountId: Long): List<AgentCommandLogEntity> =
        agentCommandLogDao.getCommandLogsOnce(accountId)

    suspend fun recordAgentCommandLog(entry: AgentCommandLogEntity): Long =
        agentCommandLogDao.insertCommandLog(entry)

    suspend fun clearAgentCommandLogs(accountId: Long) {
        agentCommandLogDao.clearCommandLogs(accountId)
    }

    // --- Agent Lifecycle & Operational Status Log ---
    fun observeAgentStatusLogs(accountId: Long): Flow<List<AgentStatusLogEntity>> =
        agentStatusLogDao.observeStatusLogs(accountId)

    suspend fun getAgentStatusLogsOnce(accountId: Long): List<AgentStatusLogEntity> =
        agentStatusLogDao.getStatusLogsOnce(accountId)

    suspend fun recordAgentStatusTransition(
        accountId: Long,
        agentName: String,
        agentRole: String,
        newStatus: String,
        activeTask: String = "",
        detail: String = ""
    ): Long {
        val cleanName = agentName.trim().ifBlank { "OMa" }
        val latest = agentStatusLogDao.getLatestStatusForAgent(accountId, cleanName)
        val prevStatus = latest?.currentStatus ?: "OFFLINE"
        return agentStatusLogDao.insertStatusLog(
            AgentStatusLogEntity(
                accountId = accountId,
                agentName = cleanName,
                agentRole = agentRole,
                previousStatus = prevStatus,
                currentStatus = newStatus.uppercase(Locale.US),
                activeTask = activeTask.take(120),
                detail = detail.take(280),
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearAgentStatusLogs(accountId: Long) {
        agentStatusLogDao.clearStatusLogs(accountId)
    }

    /**
     * Platform-Wide Save Checkpoint:
     * 1. Flushes any unsaved active editor buffer to Room SQLite + local sandbox filesystem.
     * 2. Re-verifies and mirrors every project's files onto the local sandbox filesystem.
     * 3. Seals a verifiable SHA-256 restore snapshot for the active project (when requested).
     * 4. Audits SHA-256 cryptographic ledger integrity & appends a PLATFORM_SAVE ledger block.
     * 5. Records both an auditable Agent Command Log entry and Agent Status Log transitions.
     */
    suspend fun executePlatformWideSave(
        accountId: Long,
        activeProjectId: Long?,
        dirtyFilePath: String? = null,
        dirtyFileContent: String? = null,
        triggerSource: String = "MANUAL_SAVE",
        sealSnapshot: Boolean = true
    ): PlatformSaveReport {
        val startedAt = System.currentTimeMillis()
        recordAgentStatusTransition(
            accountId = accountId,
            agentName = "Platform Save Engine",
            agentRole = "PERSISTENCE",
            newStatus = "SAVING",
            activeTask = triggerSource,
            detail = "Flushing editor buffers, sandbox mirrors, snapshots & ledger checkpoint"
        )

        var flushedPath: String? = null
        var syncedProjects = 0
        var verifiedFiles = 0
        var snapshotHash: String? = null
        var totalTasks = 0

        return try {
            if (activeProjectId != null && !dirtyFilePath.isNullOrBlank() && dirtyFileContent != null) {
                saveFile(activeProjectId, dirtyFilePath, dirtyFileContent, actor = "PLATFORM_SAVE")
                flushedPath = dirtyFilePath
            }

            val allProjects = projectDao.getProjectsForAccountOnce(accountId)
            allProjects.forEach { proj ->
                val projFiles = fileDao.getFilesForProjectOnce(proj.id)
                projFiles.forEach { f ->
                    sandbox.writeFileToSandbox(proj.id, f.relativePath, f.content)
                    verifiedFiles++
                }
                totalTasks += taskDao.getTasksForProjectOnce(proj.id).size
                syncedProjects++
            }

            if (sealSnapshot && activeProjectId != null) {
                val snap = createSnapshot(
                    projectId = activeProjectId,
                    message = "Platform-wide save checkpoint ($triggerSource)",
                    actor = "PLATFORM_SAVE"
                )
                snapshotHash = snap.commitHash
            }

            val memories = omaMemoryDao.getMemoriesOnce(accountId)
            val templates = boilerplateTemplateDao.getTemplatesForAccountOnce(accountId)
            val savedAt = System.currentTimeMillis()
            val durationMs = (savedAt - startedAt).coerceAtLeast(1L)

            val summary = buildString {
                append("Saved $syncedProjects workspace(s), $verifiedFiles file(s), ${memories.size} memory rule(s), $totalTasks task(s), ${templates.size} template(s)")
                if (flushedPath != null) append(" · flushed $flushedPath")
                if (snapshotHash != null) append(" · snapshot $snapshotHash")
            }

            appendCryptoAudit(
                eventType = "SECURITY_GATE",
                actor = "PLATFORM_SAVE",
                target = "platform_checkpoint",
                verdict = "ALLOW",
                payloadSummary = summary,
                rawPayloadForHash = "$summary|$savedAt",
                accountId = accountId,
                projectId = activeProjectId ?: 0L
            )

            val ledgerReport = verifyCryptoAuditLedgerIntegrity()

            recordAgentCommandLog(
                AgentCommandLogEntity(
                    accountId = accountId,
                    projectId = activeProjectId ?: 0L,
                    agentName = "Platform Save Engine",
                    actionType = "PLATFORM_SAVE",
                    commandInput = triggerSource,
                    target = "All Workspaces & Vault",
                    status = if (ledgerReport.isIntact) "SUCCESS" else "BLOCKED",
                    detailSummary = summary,
                    auditPayload = "Files Verified: $verifiedFiles | Projects: $syncedProjects | Dirty Flushed: ${flushedPath ?: "none"} | Snapshot: ${snapshotHash ?: "skipped"} | Ledger Intact: ${ledgerReport.isIntact} (${ledgerReport.totalEntries} blocks)",
                    durationMs = durationMs,
                    createdAt = savedAt
                )
            )

            recordAgentStatusTransition(
                accountId = accountId,
                agentName = "Platform Save Engine",
                agentRole = "PERSISTENCE",
                newStatus = "COMPLETED",
                activeTask = triggerSource,
                detail = summary
            )

            PlatformSaveReport(
                savedAtMs = savedAt,
                flushedDirtyFile = flushedPath,
                syncedProjectCount = syncedProjects,
                verifiedFileCount = verifiedFiles,
                snapshotCommitHash = snapshotHash,
                memoryCount = memories.size,
                taskCount = totalTasks,
                templateCount = templates.size,
                ledgerIntact = ledgerReport.isIntact,
                durationMs = durationMs,
                summary = summary
            )
        } catch (t: Throwable) {
            val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            recordAgentCommandLog(
                AgentCommandLogEntity(
                    accountId = accountId,
                    projectId = activeProjectId ?: 0L,
                    agentName = "Platform Save Engine",
                    actionType = "PLATFORM_SAVE",
                    commandInput = triggerSource,
                    target = "All Workspaces & Vault",
                    status = "FAILED",
                    detailSummary = "Platform-wide save failed: ${t.message ?: "unknown error"}",
                    auditPayload = t.stackTraceToString().take(400),
                    durationMs = elapsed
                )
            )
            recordAgentStatusTransition(
                accountId = accountId,
                agentName = "Platform Save Engine",
                agentRole = "PERSISTENCE",
                newStatus = "ERROR",
                activeTask = triggerSource,
                detail = t.message ?: "Save failed"
            )
            throw t
        }
    }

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

    suspend fun updateProjectContainerConfig(
        projectId: Long,
        category: String,
        containerProfile: String,
        vibeMode: String,
        tagsCsv: String
    ) {
        projectDao.updateProjectContainerConfig(
            projectId = projectId,
            category = category,
            containerProfile = containerProfile,
            vibeMode = vibeMode,
            tagsCsv = tagsCsv.trim()
        )
        appendCryptoAudit(
            eventType = "SECURITY_GATE",
            actor = "IDE_USER",
            target = "project#$projectId",
            verdict = "ALLOW",
            payloadSummary = "Updated container=$containerProfile, category=$category, vibe=$vibeMode",
            projectId = projectId
        )
    }

    suspend fun getFilesOnce(projectId: Long): List<WorkspaceFileEntity> =
        fileDao.getFilesForProjectOnce(projectId)

    suspend fun getRecentFilesAcrossProjects(limit: Int = 60): List<WorkspaceFileEntity> =
        fileDao.getRecentFilesAcrossProjects(limit)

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
            appendCryptoAudit(
                eventType = "FILE_CHANGE",
                actor = actor,
                target = cleanPath,
                verdict = "ALLOW",
                payloadSummary = "Saved $cleanPath (${content.length} chars, SHA-256 ${hash.take(12)})",
                rawPayloadForHash = "$cleanPath:$hash",
                projectId = projectId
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
        appendCryptoAudit(
            eventType = "FILE_CHANGE",
            actor = actor,
            target = cleanPath,
            verdict = "INFO",
            payloadSummary = "Deleted file $cleanPath from isolated sandbox",
            projectId = projectId
        )
    }

    suspend fun createProject(
        accountId: Long,
        name: String,
        description: String,
        templateType: String,
        category: String = when (templateType) {
            "WEB_APP" -> "WEB_APP"
            "KOTLIN_ANDROID" -> "MOBILE_ANDROID"
            "PYTHON_AGENT" -> "AI_ML"
            else -> "GENERAL"
        },
        containerProfile: String = "STRICT_SANDBOX",
        vibeMode: String = "PRODUCTION_ENGINEER",
        tagsCsv: String = ""
    ): Long {
        val cleanName = name.trim().ifBlank { "Sovereign Project" }.take(48)
        val cleanDesc = description.trim().ifBlank { "Local zero-trust workspace" }.take(160)
        val projectId = projectDao.insertProject(
            WorkspaceProjectEntity(
                accountId = accountId,
                name = cleanName,
                description = cleanDesc,
                templateType = templateType,
                category = category,
                containerProfile = containerProfile,
                vibeMode = vibeMode,
                tagsCsv = tagsCsv.trim()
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
                text = "Primary Operator online for **$cleanName** (`$category` · `$containerProfile`). Tell me what to build, manage tasks in the Tasks tab, upload files, or switch Vibe Modes above.",
                providerLabel = "Aegis Primary Operator",
                previewReady = templateType == "WEB_APP"
            )
        )
        logAudit("SANDBOX", "IDE_USER", cleanName, "ALLOW", "Created containerized project in account#$accountId ($category/$containerProfile)")
        appendCryptoAudit(
            eventType = "SECURITY_GATE",
            actor = "IDE_USER",
            target = cleanName,
            verdict = "ALLOW",
            payloadSummary = "Provisioned containerized workspace '$cleanName' ($category / $containerProfile / $vibeMode)",
            accountId = accountId,
            projectId = projectId
        )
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
     * Zero-Touch Production Auto-Setup:
     * Provisions a spotless single Sovereign account, 5 specialist AI agents, 4 reusable stack
     * boilerplate templates, and 1 clean workspace with zero demo/test data or pre-connected platforms.
     */
    suspend fun ensureEnterpriseSeedData(): Long {
        sandbox.ensurePrivateRuntimeDirs()
        val existing = accountDao.getAllAccountsOnce()
        if (existing.isNotEmpty()) {
            existing.forEach { ensureBuiltInBoilerplateTemplates(it.id) }
            return existing.first().id
        }

        val primaryAccountId = accountDao.insertAccount(
            EnterpriseAccountEntity(
                orgName = "Sovereign Studio",
                handle = "sovereign",
                tierLabel = "SOVEREIGN_PERSONAL",
                isolationNamespace = "ns_sovereign_core"
            )
        )
        seedDefaultWorkforceForAccount(primaryAccountId)
        seedDefaultOpsForAccount(primaryAccountId)
        ensureBuiltInBoilerplateTemplates(primaryAccountId)

        val projectId = projectDao.insertProject(
            WorkspaceProjectEntity(
                accountId = primaryAccountId,
                name = "Main Workspace",
                description = "Clean local zero-trust workspace ready for any language or stack.",
                templateType = "BLANK",
                category = "GENERAL",
                containerProfile = "STRICT_SANDBOX",
                vibeMode = "PRODUCTION_ENGINEER",
                tagsCsv = ""
            )
        )
        saveFile(
            projectId = projectId,
            relativePath = "README.md",
            content = "# Main Workspace\n\nSovereign zero-trust workspace initialized on device.\n\n- Command the **Operator** to scaffold or build in any language.\n- Open **Enterprise > Templates & Stacks** to spin up reusable boilerplate stacks.\n- Open **Enterprise > GitHub & Deploy** to connect your encrypted Git accounts.\n",
            actor = "SEED"
        )
        insertOperatorMessage(
            OperatorChatMessageEntity(
                accountId = primaryAccountId,
                projectId = projectId,
                senderRole = "OPERATOR",
                text = "Aegis Sovereign IDE auto-setup complete. Zero-Trust Air-Gap, full behind-the-scenes thinking traces, 6-hour backups, and local .gguf model detection are active. Tell me what you want to build or pick a stack blueprint from New Project.",
                providerLabel = "Aegis Primary Operator",
                previewReady = false
            )
        )
        appendCryptoAudit(
            eventType = "LEDGER_CHECKPOINT",
            actor = "AEGIS_AUTO_SETUP",
            target = "sovereign_vault",
            verdict = "ALLOW",
            payloadSummary = "Clean production first-launch auto-setup complete (0 third-party integrations, Air-Gap ON)",
            accountId = primaryAccountId,
            projectId = projectId
        )
        omaMemoryDao.upsertMemory(
            OmaMemoryEntity(
                accountId = primaryAccountId,
                category = "ARCHITECTURE",
                memoryKey = "Zero-Trust Sovereignty Rule",
                memoryValue = "All workspaces stay local-first with Air-Gap enabled by default, zero telemetry, and hardware-encrypted Git tokens.",
                pinned = true,
                source = "SYSTEM"
            )
        )
        omaChatDao.insertMessage(
            OmaChatMessageEntity(
                accountId = primaryAccountId,
                senderRole = "OMA",
                text = "OMa online. I oversee your workspaces, specialist agents, templates, encrypted Git vault, backups, and security posture. Give me any plain-English command—for example: \"Create a Python FastAPI project called PulseAPI and add a task for JWT auth\", \"Remember my preferred stack rules\", \"Save all platform state\", or \"Audit system health and verify the SHA-256 ledger\".",
                providerLabel = "OMa Operations Manager"
            )
        )
        recordAgentStatusTransition(
            accountId = primaryAccountId,
            agentName = "OMa",
            agentRole = "OPERATIONS_MANAGER",
            newStatus = "ONLINE",
            activeTask = "System Bootstrap",
            detail = "Operations Manager initialized with Zero-Trust Air-Gap and persistent memory active."
        )
        recordAgentStatusTransition(
            accountId = primaryAccountId,
            agentName = "Aegis Primary Operator",
            agentRole = "PRIMARY_OPERATOR",
            newStatus = "ONLINE",
            activeTask = "Workspace Ready",
            detail = "Primary Operator standing by on Main Workspace."
        )
        recordAgentCommandLog(
            AgentCommandLogEntity(
                accountId = primaryAccountId,
                projectId = projectId,
                agentName = "OMa",
                actionType = "SYSTEM_BOOTSTRAP",
                commandInput = "Zero-Touch Production Auto-Setup",
                target = "Sovereign Studio",
                status = "SUCCESS",
                detailSummary = "Bootstrapped clean local workspace, 5 workforce agents, 4 stack templates, and SHA-256 ledger.",
                auditPayload = "Account#$primaryAccountId | Project#$projectId | Air-Gap=ON | Telemetry=OFF",
                durationMs = 1L
            )
        )
        return primaryAccountId
    }

    /**
     * Wipes all local Room tables, workspace sandboxes, test logs, and temporary data,
     * then immediately bootstraps a fresh clean production slate.
     */
    suspend fun factoryResetToCleanProductionSlate(): Long {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            db.clearAllTables()
        }
        sandbox.deleteAllSandboxes()
        return ensureEnterpriseSeedData()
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
