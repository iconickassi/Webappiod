package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EnterpriseAccountDao {
    @Query("SELECT * FROM enterprise_accounts ORDER BY createdAt ASC")
    fun observeAccounts(): Flow<List<EnterpriseAccountEntity>>

    @Query("SELECT * FROM enterprise_accounts ORDER BY createdAt ASC")
    suspend fun getAllAccountsOnce(): List<EnterpriseAccountEntity>

    @Query("SELECT * FROM enterprise_accounts WHERE id = :accountId LIMIT 1")
    suspend fun getAccountById(accountId: Long): EnterpriseAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(account: EnterpriseAccountEntity): Long

    @Query("DELETE FROM enterprise_accounts WHERE id = :accountId")
    suspend fun deleteAccountById(accountId: Long)
}

@Dao
interface WorkforceAgentDao {
    @Query("SELECT * FROM workforce_agents WHERE accountId = :accountId ORDER BY createdAt ASC")
    fun observeWorkforce(accountId: Long): Flow<List<WorkforceAgentEntity>>

    @Query("SELECT * FROM workforce_agents WHERE accountId = :accountId ORDER BY createdAt ASC")
    suspend fun getWorkforceOnce(accountId: Long): List<WorkforceAgentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAgent(agent: WorkforceAgentEntity): Long

    @Query("DELETE FROM workforce_agents WHERE id = :agentId")
    suspend fun deleteAgentById(agentId: Long)
}

@Dao
interface OperatorChatDao {
    @Query("SELECT * FROM operator_chat_messages WHERE projectId = :projectId ORDER BY createdAt ASC, id ASC")
    fun observeChatForProject(projectId: Long): Flow<List<OperatorChatMessageEntity>>

    @Query("SELECT * FROM operator_chat_messages WHERE projectId = :projectId ORDER BY createdAt ASC, id ASC")
    suspend fun getChatForProjectOnce(projectId: Long): List<OperatorChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: OperatorChatMessageEntity): Long

    @Query("UPDATE operator_chat_messages SET patchStatus = :status WHERE id = :messageId")
    suspend fun updatePatchStatus(messageId: Long, status: String)
}

@Dao
interface WorkspaceProjectDao {
    @Query("SELECT * FROM workspace_projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<WorkspaceProjectEntity>>

    @Query("SELECT * FROM workspace_projects WHERE accountId = :accountId ORDER BY updatedAt DESC")
    fun observeProjectsForAccount(accountId: Long): Flow<List<WorkspaceProjectEntity>>

    @Query("SELECT * FROM workspace_projects ORDER BY updatedAt DESC")
    suspend fun getAllProjectsOnce(): List<WorkspaceProjectEntity>

    @Query("SELECT * FROM workspace_projects WHERE accountId = :accountId ORDER BY updatedAt DESC")
    suspend fun getProjectsForAccountOnce(accountId: Long): List<WorkspaceProjectEntity>

    @Query("SELECT * FROM workspace_projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: Long): WorkspaceProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: WorkspaceProjectEntity): Long

    @Query("UPDATE workspace_projects SET updatedAt = :timestamp WHERE id = :projectId")
    suspend fun touchProject(projectId: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE workspace_projects SET githubRepo = :repo, githubBranch = :branch, updatedAt = :timestamp WHERE id = :projectId")
    suspend fun updateGithubLink(projectId: Long, repo: String, branch: String, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE workspace_projects SET assignedGithubAccountId = :githubAccountId, updatedAt = :timestamp WHERE id = :projectId")
    suspend fun updateAssignedGithubAccount(projectId: Long, githubAccountId: Long?, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE workspace_projects SET category = :category, containerProfile = :containerProfile, vibeMode = :vibeMode, tagsCsv = :tagsCsv, updatedAt = :timestamp WHERE id = :projectId")
    suspend fun updateProjectContainerConfig(
        projectId: Long,
        category: String,
        containerProfile: String,
        vibeMode: String,
        tagsCsv: String,
        timestamp: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM workspace_projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: Long)
}

@Dao
interface WorkspaceFileDao {
    @Query("SELECT * FROM workspace_files WHERE projectId = :projectId ORDER BY relativePath ASC")
    fun observeFilesForProject(projectId: Long): Flow<List<WorkspaceFileEntity>>

    @Query("SELECT * FROM workspace_files WHERE projectId = :projectId ORDER BY relativePath ASC")
    suspend fun getFilesForProjectOnce(projectId: Long): List<WorkspaceFileEntity>

    @Query("SELECT * FROM workspace_files WHERE projectId = :projectId AND relativePath = :relativePath LIMIT 1")
    suspend fun getFileByPath(projectId: Long, relativePath: String): WorkspaceFileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFile(file: WorkspaceFileEntity): Long

    @Update
    suspend fun updateFile(file: WorkspaceFileEntity)

    @Query("SELECT * FROM workspace_files ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun getRecentFilesAcrossProjects(limit: Int = 60): List<WorkspaceFileEntity>

    @Query("DELETE FROM workspace_files WHERE projectId = :projectId AND relativePath = :relativePath")
    suspend fun deleteFileByPath(projectId: Long, relativePath: String)

    @Query("DELETE FROM workspace_files WHERE projectId = :projectId")
    suspend fun deleteAllFilesForProject(projectId: Long)
}

@Dao
interface WorkspaceSnapshotDao {
    @Query("SELECT * FROM workspace_snapshots WHERE projectId = :projectId ORDER BY createdAt DESC LIMIT 50")
    fun observeSnapshots(projectId: Long): Flow<List<WorkspaceSnapshotEntity>>

    @Query("SELECT * FROM workspace_snapshots WHERE id = :snapshotId LIMIT 1")
    suspend fun getSnapshotById(snapshotId: Long): WorkspaceSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: WorkspaceSnapshotEntity): Long
}

@Dao
interface AgentRunDao {
    @Query("SELECT * FROM agent_runs WHERE projectId = :projectId ORDER BY createdAt DESC LIMIT 30")
    fun observeRunsForProject(projectId: Long): Flow<List<AgentRunEntity>>

    @Query("SELECT * FROM agent_runs WHERE id = :runId LIMIT 1")
    suspend fun getRunById(runId: Long): AgentRunEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRun(run: AgentRunEntity): Long

    @Query("UPDATE agent_runs SET status = :status WHERE id = :runId")
    suspend fun updateStatus(runId: Long, status: String)
}

@Dao
interface SecurityAuditDao {
    @Query("SELECT * FROM security_audit_logs ORDER BY timestamp DESC LIMIT 120")
    fun observeAuditLogs(): Flow<List<SecurityAuditEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: SecurityAuditEntity): Long

    @Query("DELETE FROM security_audit_logs")
    suspend fun clearLogs()
}

@Dao
interface AiOpsPolicyDao {
    @Query("SELECT * FROM ai_ops_policies WHERE accountId = :accountId LIMIT 1")
    fun observePolicy(accountId: Long): Flow<AiOpsPolicyEntity?>

    @Query("SELECT * FROM ai_ops_policies WHERE accountId = :accountId LIMIT 1")
    suspend fun getPolicyOnce(accountId: Long): AiOpsPolicyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPolicy(policy: AiOpsPolicyEntity): Long
}

@Dao
interface ConnectedPlatformDao {
    @Query("SELECT * FROM connected_platforms WHERE accountId = :accountId ORDER BY createdAt ASC")
    fun observePlatforms(accountId: Long): Flow<List<ConnectedPlatformEntity>>

    @Query("SELECT * FROM connected_platforms WHERE accountId = :accountId ORDER BY createdAt ASC")
    suspend fun getPlatformsOnce(accountId: Long): List<ConnectedPlatformEntity>

    @Query("SELECT * FROM connected_platforms WHERE id = :platformId LIMIT 1")
    suspend fun getPlatformById(platformId: Long): ConnectedPlatformEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlatform(platform: ConnectedPlatformEntity): Long

    @Query("UPDATE connected_platforms SET lastStatus = :status, lastStatusMessage = :message, lastCheckedAt = :timestamp WHERE id = :platformId")
    suspend fun updatePlatformStatus(platformId: Long, status: String, message: String, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM connected_platforms WHERE id = :platformId")
    suspend fun deletePlatformById(platformId: Long)
}

@Dao
interface GitHubAccountDao {
    @Query("SELECT * FROM github_accounts WHERE enterpriseAccountId = :enterpriseAccountId ORDER BY createdAt ASC")
    fun observeGitHubAccounts(enterpriseAccountId: Long): Flow<List<GitHubAccountEntity>>

    @Query("SELECT * FROM github_accounts WHERE enterpriseAccountId = :enterpriseAccountId ORDER BY createdAt ASC")
    suspend fun getGitHubAccountsOnce(enterpriseAccountId: Long): List<GitHubAccountEntity>

    @Query("SELECT * FROM github_accounts WHERE id = :githubAccountId LIMIT 1")
    suspend fun getGitHubAccountById(githubAccountId: Long): GitHubAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGitHubAccount(account: GitHubAccountEntity): Long

    @Query("UPDATE github_accounts SET verifiedLogin = :login, lastStatus = :status, lastStatusMessage = :message WHERE id = :githubAccountId")
    suspend fun updateVerificationStatus(githubAccountId: Long, login: String, status: String, message: String)

    @Query("DELETE FROM github_accounts WHERE id = :githubAccountId")
    suspend fun deleteGitHubAccountById(githubAccountId: Long)
}

@Dao
interface AutonomousOpsRunDao {
    @Query("SELECT * FROM autonomous_ops_runs WHERE projectId = :projectId ORDER BY createdAt DESC LIMIT 40")
    fun observeRunsForProject(projectId: Long): Flow<List<AutonomousOpsRunEntity>>

    @Query("SELECT * FROM autonomous_ops_runs WHERE accountId = :accountId ORDER BY createdAt DESC LIMIT 50")
    fun observeRunsForAccount(accountId: Long): Flow<List<AutonomousOpsRunEntity>>

    @Query("SELECT * FROM autonomous_ops_runs WHERE accountId = :accountId ORDER BY createdAt DESC LIMIT 50")
    suspend fun getRunsForAccountOnce(accountId: Long): List<AutonomousOpsRunEntity>

    @Query("SELECT * FROM autonomous_ops_runs WHERE id = :runId LIMIT 1")
    suspend fun getRunById(runId: Long): AutonomousOpsRunEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRun(run: AutonomousOpsRunEntity): Long

    @Query("UPDATE autonomous_ops_runs SET status = :status, summary = :summary, stagesJson = :stagesJson, completedAt = :completedAt WHERE id = :runId")
    suspend fun updateRunProgress(runId: Long, status: String, summary: String, stagesJson: String, completedAt: Long)

    @Query("DELETE FROM autonomous_ops_runs WHERE projectId = :projectId")
    suspend fun clearRunsForProject(projectId: Long)
}

@Dao
interface LocalRuntimeAssetDao {
    @Query("SELECT * FROM local_runtime_assets WHERE accountId = :accountId ORDER BY createdAt DESC")
    fun observeAssets(accountId: Long): Flow<List<LocalRuntimeAssetEntity>>

    @Query("SELECT * FROM local_runtime_assets WHERE accountId = :accountId ORDER BY createdAt DESC")
    suspend fun getAssetsOnce(accountId: Long): List<LocalRuntimeAssetEntity>

    @Query("SELECT * FROM local_runtime_assets WHERE id = :assetId LIMIT 1")
    suspend fun getAssetById(assetId: Long): LocalRuntimeAssetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAsset(asset: LocalRuntimeAssetEntity): Long

    @Query("UPDATE local_runtime_assets SET isActive = 0 WHERE accountId = :accountId AND assetType = 'GGUF_MODEL'")
    suspend fun deactivateAllGgufModels(accountId: Long)

    @Query("UPDATE local_runtime_assets SET isActive = :active WHERE id = :assetId")
    suspend fun setAssetActive(assetId: Long, active: Boolean)

    @Query("DELETE FROM local_runtime_assets WHERE id = :assetId")
    suspend fun deleteAssetById(assetId: Long)
}

@Dao
interface AiTraceEventDao {
    @Query("SELECT * FROM ai_trace_events ORDER BY createdAt DESC LIMIT 250")
    fun observeAllTraces(): Flow<List<AiTraceEventEntity>>

    @Query("SELECT * FROM ai_trace_events WHERE accountId = :accountId ORDER BY createdAt DESC LIMIT 250")
    fun observeTracesForAccount(accountId: Long): Flow<List<AiTraceEventEntity>>

    @Query("SELECT * FROM ai_trace_events ORDER BY createdAt DESC LIMIT 500")
    suspend fun getRecentTracesOnce(): List<AiTraceEventEntity>

    @Query("SELECT * FROM ai_trace_events WHERE accountId = :accountId ORDER BY createdAt DESC LIMIT 250")
    suspend fun getTracesForAccountOnce(accountId: Long): List<AiTraceEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrace(trace: AiTraceEventEntity): Long

    @Query("DELETE FROM ai_trace_events")
    suspend fun clearAllTraces()
}

@Dao
interface BackupExportRecordDao {
    @Query("SELECT * FROM backup_export_records ORDER BY createdAt DESC LIMIT 50")
    fun observeBackupRecords(): Flow<List<BackupExportRecordEntity>>

    @Query("SELECT * FROM backup_export_records ORDER BY createdAt DESC LIMIT 50")
    suspend fun getBackupRecordsOnce(): List<BackupExportRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: BackupExportRecordEntity): Long
}

@Dao
interface CryptoAuditLedgerDao {
    @Query("SELECT * FROM crypto_audit_ledger ORDER BY sequenceNumber DESC LIMIT 300")
    fun observeLedger(): Flow<List<CryptoAuditLedgerEntity>>

    @Query("SELECT COUNT(*) FROM crypto_audit_ledger")
    fun observeEntryCount(): Flow<Int>

    @Query("SELECT * FROM crypto_audit_ledger ORDER BY sequenceNumber ASC")
    suspend fun getAllOrderedAsc(): List<CryptoAuditLedgerEntity>

    @Query("SELECT * FROM crypto_audit_ledger ORDER BY sequenceNumber DESC LIMIT 1")
    suspend fun getLatestEntry(): CryptoAuditLedgerEntity?

    @Query("SELECT COUNT(*) FROM crypto_audit_ledger")
    suspend fun getEntryCount(): Int

    @Query("SELECT COALESCE(SUM(LENGTH(payloadSummary) + LENGTH(actor) + LENGTH(target) + LENGTH(entryHash) + LENGTH(previousEntryHash) + LENGTH(payloadSha256) + 128), 0) FROM crypto_audit_ledger")
    suspend fun getEstimatedBytes(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEntry(entry: CryptoAuditLedgerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<CryptoAuditLedgerEntity>)

    @Query("DELETE FROM crypto_audit_ledger")
    suspend fun deleteAllEntries()
}

@Dao
interface WorkspaceTaskDao {
    @Query("SELECT * FROM workspace_tasks WHERE projectId = :projectId ORDER BY CASE status WHEN 'IN_PROGRESS' THEN 0 WHEN 'AI_REVIEW' THEN 1 WHEN 'BACKLOG' THEN 2 ELSE 3 END, updatedAt DESC")
    fun observeTasksForProject(projectId: Long): Flow<List<WorkspaceTaskEntity>>

    @Query("SELECT * FROM workspace_tasks WHERE accountId = :accountId ORDER BY updatedAt DESC")
    fun observeTasksForAccount(accountId: Long): Flow<List<WorkspaceTaskEntity>>

    @Query("SELECT * FROM workspace_tasks WHERE projectId = :projectId ORDER BY updatedAt DESC")
    suspend fun getTasksForProjectOnce(projectId: Long): List<WorkspaceTaskEntity>

    @Query("SELECT * FROM workspace_tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: Long): WorkspaceTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: WorkspaceTaskEntity): Long

    @Query("UPDATE workspace_tasks SET status = :status, updatedAt = :timestamp WHERE id = :taskId")
    suspend fun updateTaskStatus(taskId: Long, status: String, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM workspace_tasks WHERE id = :taskId")
    suspend fun deleteTaskById(taskId: Long)
}

@Dao
interface ProjectBoilerplateTemplateDao {
    @Query("SELECT * FROM project_boilerplate_templates WHERE accountId = :accountId ORDER BY isBuiltIn ASC, updatedAt DESC")
    fun observeTemplatesForAccount(accountId: Long): Flow<List<ProjectBoilerplateTemplateEntity>>

    @Query("SELECT * FROM project_boilerplate_templates WHERE accountId = :accountId ORDER BY isBuiltIn ASC, updatedAt DESC")
    suspend fun getTemplatesForAccountOnce(accountId: Long): List<ProjectBoilerplateTemplateEntity>

    @Query("SELECT * FROM project_boilerplate_templates WHERE id = :templateId LIMIT 1")
    suspend fun getTemplateById(templateId: Long): ProjectBoilerplateTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(template: ProjectBoilerplateTemplateEntity): Long

    @Query("DELETE FROM project_boilerplate_templates WHERE id = :templateId")
    suspend fun deleteTemplateById(templateId: Long)
}

@Dao
interface OmaMemoryDao {
    @Query("SELECT * FROM oma_persistent_memory WHERE accountId = :accountId ORDER BY pinned DESC, updatedAt DESC")
    fun observeMemories(accountId: Long): Flow<List<OmaMemoryEntity>>

    @Query("SELECT * FROM oma_persistent_memory WHERE accountId = :accountId ORDER BY pinned DESC, updatedAt DESC")
    suspend fun getMemoriesOnce(accountId: Long): List<OmaMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(memory: OmaMemoryEntity): Long

    @Query("UPDATE oma_persistent_memory SET pinned = :pinned, updatedAt = :timestamp WHERE id = :memoryId")
    suspend fun setPinned(memoryId: Long, pinned: Boolean, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM oma_persistent_memory WHERE id = :memoryId")
    suspend fun deleteMemoryById(memoryId: Long)
}

@Dao
interface OmaChatDao {
    @Query("SELECT * FROM oma_chat_messages WHERE accountId = :accountId ORDER BY createdAt ASC LIMIT 200")
    fun observeChat(accountId: Long): Flow<List<OmaChatMessageEntity>>

    @Query("SELECT * FROM oma_chat_messages WHERE accountId = :accountId ORDER BY createdAt DESC LIMIT 50")
    suspend fun getRecentChatOnce(accountId: Long): List<OmaChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: OmaChatMessageEntity): Long

    @Query("DELETE FROM oma_chat_messages WHERE accountId = :accountId")
    suspend fun clearChatForAccount(accountId: Long)
}

@Dao
interface OmaNotificationDao {
    @Query("SELECT * FROM oma_notifications ORDER BY createdAt DESC LIMIT 120")
    fun observeNotifications(): Flow<List<OmaNotificationEntity>>

    @Query("SELECT COUNT(*) FROM oma_notifications WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Query("SELECT * FROM oma_notifications ORDER BY createdAt DESC LIMIT 60")
    suspend fun getNotificationsOnce(): List<OmaNotificationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: OmaNotificationEntity): Long

    @Query("UPDATE oma_notifications SET isRead = 1 WHERE id = :notificationId")
    suspend fun markRead(notificationId: Long)

    @Query("UPDATE oma_notifications SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllRead()

    @Query("DELETE FROM oma_notifications WHERE id = :notificationId")
    suspend fun deleteById(notificationId: Long)

    @Query("DELETE FROM oma_notifications")
    suspend fun clearAll()
}

@Dao
interface AgentCommandLogDao {
    @Query("SELECT * FROM agent_command_logs WHERE accountId = :accountId OR accountId = 0 ORDER BY createdAt DESC, id DESC LIMIT 300")
    fun observeCommandLogs(accountId: Long): Flow<List<AgentCommandLogEntity>>

    @Query("SELECT * FROM agent_command_logs WHERE accountId = :accountId OR accountId = 0 ORDER BY createdAt DESC, id DESC LIMIT 300")
    suspend fun getCommandLogsOnce(accountId: Long): List<AgentCommandLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCommandLog(entry: AgentCommandLogEntity): Long

    @Query("DELETE FROM agent_command_logs WHERE accountId = :accountId OR accountId = 0")
    suspend fun clearCommandLogs(accountId: Long)
}

@Dao
interface AgentStatusLogDao {
    @Query("SELECT * FROM agent_status_logs WHERE accountId = :accountId OR accountId = 0 ORDER BY createdAt DESC, id DESC LIMIT 250")
    fun observeStatusLogs(accountId: Long): Flow<List<AgentStatusLogEntity>>

    @Query("SELECT * FROM agent_status_logs WHERE accountId = :accountId OR accountId = 0 ORDER BY createdAt DESC, id DESC LIMIT 250")
    suspend fun getStatusLogsOnce(accountId: Long): List<AgentStatusLogEntity>

    @Query("SELECT * FROM agent_status_logs WHERE (accountId = :accountId OR accountId = 0) AND agentName = :agentName ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun getLatestStatusForAgent(accountId: Long, agentName: String): AgentStatusLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStatusLog(entry: AgentStatusLogEntity): Long

    @Query("DELETE FROM agent_status_logs WHERE accountId = :accountId OR accountId = 0")
    suspend fun clearStatusLogs(accountId: Long)
}

