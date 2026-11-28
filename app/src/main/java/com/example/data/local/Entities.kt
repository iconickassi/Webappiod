package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "enterprise_accounts")
data class EnterpriseAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orgName: String,
    val handle: String,
    val tierLabel: String, // SOVEREIGN_PERSONAL, ENTERPRISE_PROD, CLIENT_SANDBOX
    val isolationNamespace: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "workforce_agents",
    foreignKeys = [
        ForeignKey(
            entity = EnterpriseAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accountId"])]
)
data class WorkforceAgentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val name: String,
    val role: String, // PRIMARY_OPERATOR, ARCHITECT, UI_BUILDER, BACKEND_ENGINEER, SECURITY_AUDITOR, DEVOPS_GITHUB
    val directive: String,
    val autonomyLevel: String, // AUTO_CODE, REVIEW_REQUIRED
    val accentHex: String = "#10E89A",
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "workspace_projects",
    foreignKeys = [
        ForeignKey(
            entity = EnterpriseAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accountId"])]
)
data class WorkspaceProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long = 1L,
    val name: String,
    val description: String,
    val templateType: String,
    val category: String = "GENERAL", // GENERAL, WEB_APP, MOBILE_ANDROID, AI_ML, BACKEND_API, DEVOPS_INFRA, CLIENT_WORK, RESEARCH
    val containerProfile: String = "STRICT_SANDBOX", // STRICT_SANDBOX, AIR_GAPPED_VAULT, DEV_CONTAINER, STAGING_ISOLATED
    val vibeMode: String = "PRODUCTION_ENGINEER", // VIBE_BUILDER, PRODUCTION_ENGINEER, ARCHITECT_DEEP, RAPID_PROTOTYPE, SECURITY_HARDEN
    val tagsCsv: String = "",
    val githubRepo: String = "",
    val githubBranch: String = "main",
    val assignedGithubAccountId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "workspace_files",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["projectId", "relativePath"], unique = true)
    ]
)
data class WorkspaceFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val relativePath: String,
    val language: String,
    val content: String,
    val sha256: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "operator_chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId"]), Index(value = ["accountId"])]
)
data class OperatorChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val projectId: Long,
    val senderRole: String, // USER, OPERATOR
    val text: String,
    val attachmentsJson: String = "[]",
    val delegationStepsJson: String = "[]",
    val patchesJson: String = "[]",
    val patchStatus: String = "NONE", // NONE, PLANNED, APPLIED, REVERTED
    val providerLabel: String = "",
    val previewReady: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "workspace_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId"])]
)
data class WorkspaceSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val message: String,
    val commitHash: String,
    val fileCount: Int,
    val filesJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "agent_runs",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId"])]
)
data class AgentRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val prompt: String,
    val providerLabel: String,
    val planStepsJson: String,
    val summary: String,
    val patchesJson: String,
    val status: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "security_audit_logs")
data class SecurityAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val category: String,
    val actor: String,
    val target: String,
    val verdict: String,
    val details: String
)

/**
 * Per-account AI Management & Autonomous DevOps Governance policy.
 */
@Entity(
    tableName = "ai_ops_policies",
    foreignKeys = [
        ForeignKey(
            entity = EnterpriseAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accountId"], unique = true)]
)
data class AiOpsPolicyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val autonomyMode: String = "SUPERVISED_APPROVAL", // SUPERVISED_APPROVAL, GUARDED_AUTONOMOUS, EMERGENCY_FREEZE
    val requireSecurityAuditGate: Boolean = true,
    val requirePreDeploySnapshot: Boolean = true,
    val enforcePrForProtectedBranches: Boolean = true,
    val protectedBranchesCsv: String = "main,master,production,release",
    val maxFilesPerAutoCommit: Int = 25,
    val autoTriggerConnectedPlatforms: Boolean = false,
    val defaultBranchPrefix: String = "aegis/ops-",
    val opsLeadAgentName: String = "Forge GitHub DevOps",
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Connected external DevOps / deployment platform connector scoped strictly to an Enterprise Account.
 * Credentials are user-provided and stored strictly on-device.
 */
@Entity(
    tableName = "connected_platforms",
    foreignKeys = [
        ForeignKey(
            entity = EnterpriseAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accountId"])]
)
data class ConnectedPlatformEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val assignedProjectId: Long? = null, // null = workspace-wide; non-null = strictly dedicated to one project
    val name: String,
    val platformType: String, // GITHUB_ACTIONS, VERCEL, NETLIFY, CLOUDFLARE, GITLAB, CUSTOM_WEBHOOK
    val endpointUrl: String,
    val apiToken: String = "",
    val targetIdentifier: String = "", // e.g., owner/repo, project-id, site-id, workflow.yml
    val environmentLabel: String = "production", // production, staging, preview
    val enabled: Boolean = false,
    val autoDeployOnPush: Boolean = false,
    val lastStatus: String = "NOT_VERIFIED", // NOT_VERIFIED, HEALTHY, BLOCKED, ERROR, DISPATCHED
    val lastStatusMessage: String = "Configure HTTPS endpoint/token and probe connection.",
    val lastCheckedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Multi-account GitHub credential vault entry. Allows users to configure unlimited GitHub accounts
 * (personal, work, client A/B/C, orgs) and dedicate specific accounts to individual projects.
 * Stored strictly locally; never pre-seeded; egress defaults to OFF until explicitly authorized.
 */
@Entity(
    tableName = "github_accounts",
    foreignKeys = [
        ForeignKey(
            entity = EnterpriseAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["enterpriseAccountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["enterpriseAccountId"])]
)
data class GitHubAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val enterpriseAccountId: Long,
    val label: String, // e.g., "Personal", "Client Alpha", "Work GitLab"
    val providerType: String = "GITHUB", // GITHUB, GITLAB, GITEA, FORGEJO, BITBUCKET, CUSTOM_GIT
    val apiBaseUrl: String = "https://api.github.com",
    val username: String = "", // handle or @login
    val defaultOwner: String = "", // default owner/org slug
    val personalAccessToken: String, // encrypted at rest via Android Keystore AES-256-GCM; masked in UI
    val allowEgress: Boolean = false, // explicit zero-trust opt-in per Git provider account
    val verifiedLogin: String = "",
    val lastStatus: String = "UNVERIFIED", // UNVERIFIED, VERIFIED, BLOCKED, ERROR
    val lastStatusMessage: String = "Verify credentials after authorizing egress.",
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Execution record and approval queue entry for Autonomous DevOps Pipelines.
 */
@Entity(
    tableName = "autonomous_ops_runs",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId"]), Index(value = ["accountId"])]
)
data class AutonomousOpsRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val projectId: Long,
    val pipelineType: String, // FEATURE_PR_SHIP, FULL_CICD_RELEASE, PLATFORM_FANOUT_DEPLOY, REPO_TRIAGE_SYNC, WORKFLOW_DISPATCH
    val title: String,
    val initiatedBy: String, // USER, OPERATOR_AGENT, WEB_BRIDGE
    val assignedAgent: String,
    val targetRepo: String = "",
    val targetBranch: String = "main",
    val status: String, // PENDING_APPROVAL, RUNNING, SUCCEEDED, PARTIAL_BLOCKED, FAILED, REJECTED
    val summary: String,
    val stagesJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L
)

/**
 * Local uploaded runtime asset (.gguf model weights, .py automation/agent modules, configs/scripts)
 * ingested directly inside Settings with automatic setup, metadata parsing, and activation.
 */
@Entity(
    tableName = "local_runtime_assets",
    foreignKeys = [
        ForeignKey(
            entity = EnterpriseAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accountId"])]
)
data class LocalRuntimeAssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val fileName: String,
    val assetType: String, // GGUF_MODEL, PYTHON_TOOL, RUNTIME_SCRIPT
    val localPath: String,
    val sourceUri: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val metadataSummary: String = "",
    val detectedSymbols: String = "", // e.g., Python def/class names or GGUF quant/version
    val generatedSetupScript: String = "",
    val isActive: Boolean = false,
    val autoConfigured: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Unified behind-the-scenes AI Thinking, Monitoring, Tracing & Transcript Ledger
 * covering EVERY AI, model, and workforce agent across the entire platform.
 */
@Entity(
    tableName = "ai_trace_events",
    indices = [Index(value = ["accountId"]), Index(value = ["projectId"]), Index(value = ["createdAt"])]
)
data class AiTraceEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val projectId: Long = 0L,
    val sourceComponent: String, // PRIMARY_OPERATOR, LOCAL_LLM, WORKFORCE_AGENT, AUTONOMOUS_DEVOPS, RUNTIME_AUTO_SETUP
    val agentName: String,
    val modelName: String,
    val phase: String, // THINKING, DELEGATION, PROMPT_DISPATCH, RESPONSE_SYNTHESIS, TOOL_EXECUTION, OPS_PIPELINE
    val systemPromptSnapshot: String = "",
    val inputPrompt: String = "",
    val thinkingTrace: String = "",
    val outputTranscript: String = "",
    val parametersJson: String = "{}",
    val durationMs: Long = 0L,
    val estimatedTokens: Int = 0,
    val status: String = "COMPLETED", // COMPLETED, BLOCKED, ERROR
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Audit record for every 6-hour scheduled or manual backup export to the dedicated
 * local Samsung folder and iconickass@proton.me.
 */
@Entity(tableName = "backup_export_records")
data class BackupExportRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val triggerType: String, // SCHEDULED_6H, MANUAL_EXPORT, WEB_EXPORT
    val traceCount: Int,
    val localFolderStatus: String, // SAVED_SAMSUNG_SAF, SAVED_APP_VAULT, FAILED
    val localFilePath: String,
    val samsungFolderLabel: String,
    val emailRecipient: String,
    val emailDeliveryStatus: String, // RELAY_SENT, READY_FOR_PROTON_SHARE, BLOCKED_AIR_GAP, FAILED
    val emailDetails: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Append-only SHA-256 hash-chained Cryptographic Audit Ledger in local Room SQLite.
 * Records every agent action, file modification, LLM interaction, credential resolution,
 * vault login event, and WorkManager export for verifiable zero-trust transparency.
 */
@Entity(
    tableName = "crypto_audit_ledger",
    indices = [
        Index(value = ["sequenceNumber"], unique = true),
        Index(value = ["eventType"]),
        Index(value = ["projectId"]),
        Index(value = ["timestamp"])
    ]
)
data class CryptoAuditLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sequenceNumber: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val accountId: Long = 0L,
    val projectId: Long = 0L,
    val eventType: String, // AGENT_ACTION, FILE_CHANGE, MODEL_INTERACTION, AUTH_VAULT, GIT_CREDENTIAL, BACKUP_EXPORT, SECURITY_GATE
    val actor: String,
    val target: String,
    val verdict: String, // ALLOW, DENY, INFO, ERROR
    val payloadSummary: String,
    val payloadSha256: String,
    val previousEntryHash: String,
    val entryHash: String
)

/**
 * Containerized, categorized engineering task scoped strictly to an Enterprise Account & Project.
 * Enables vibe-coding task separation and 1-tap dispatch to the Primary Operator agent.
 */
@Entity(
    tableName = "workspace_tasks",
    foreignKeys = [
        ForeignKey(
            entity = WorkspaceProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId"]), Index(value = ["accountId"])]
)
data class WorkspaceTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val projectId: Long,
    val title: String,
    val description: String = "",
    val category: String = "FEATURE", // FEATURE, UI_VIBE, BUGFIX, SECURITY, DEVOPS, REFACTOR
    val priority: String = "NORMAL", // CRITICAL, HIGH, NORMAL, LOW
    val status: String = "BACKLOG", // BACKLOG, IN_PROGRESS, AI_REVIEW, DONE
    val assignedAgentName: String = "Aegis Primary Operator",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Reusable boilerplate project template storing sanitized folder structures and initial file
 * configurations for specific development stacks (e.g., Kotlin Compose, FastAPI, React/TS, Rust).
 * Supports {{PROJECT_NAME}} and {{PROJECT_SLUG}} token substitution on project creation.
 */
@Entity(
    tableName = "project_boilerplate_templates",
    foreignKeys = [
        ForeignKey(
            entity = EnterpriseAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accountId"])]
)
data class ProjectBoilerplateTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val name: String,
    val stackLabel: String, // WEB_STACK, KOTLIN_ANDROID, PYTHON_FASTAPI, TYPESCRIPT_REACT, GO_BACKEND, RUST_SERVICE, CUSTOM
    val description: String = "",
    val defaultCategory: String = "GENERAL",
    val defaultContainerProfile: String = "STRICT_SANDBOX",
    val defaultVibeMode: String = "PRODUCTION_ENGINEER",
    val foldersJson: String = "[]", // JSON array of sanitized relative folder paths
    val filesJson: String = "[]", // JSON array of {"path": "...", "content": "..."}
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Persistent cross-session memory vault owned by OMa (Operations Manager Agent).
 * Stores user preferences, architecture rules, integration policies, and project decisions
 * so OMa remembers context across sessions and autonomously applies them.
 */
@Entity(
    tableName = "oma_persistent_memory",
    foreignKeys = [
        ForeignKey(
            entity = EnterpriseAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accountId"]), Index(value = ["category"])]
)
data class OmaMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val category: String = "PREFERENCE", // PREFERENCE, ARCHITECTURE, PROJECT_RULE, INTEGRATION, WORKFLOW, DECISION
    val memoryKey: String,
    val memoryValue: String,
    val pinned: Boolean = false,
    val source: String = "USER_COMMAND", // USER_COMMAND, OMA_INFERRED, MANUAL
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Dedicated executive command chat history between the single user and OMa.
 * Captures natural-language instructions, behind-the-scenes reasoning traces, and
 * structured JSON receipts of every autonomous internal action executed.
 */
@Entity(
    tableName = "oma_chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = EnterpriseAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["accountId"]), Index(value = ["createdAt"])]
)
data class OmaChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val senderRole: String, // USER, OMA
    val text: String,
    val thinkingTrace: String = "",
    val executedActionsJson: String = "[]", // JSON array of {type, target, status, detail}
    val providerLabel: String = "OMa Operations Manager",
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Unified local notification center backing both Android system alerts and in-app alert feeds.
 */
@Entity(
    tableName = "oma_notifications",
    indices = [Index(value = ["accountId"]), Index(value = ["isRead"]), Index(value = ["createdAt"])]
)
data class OmaNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long = 0L,
    val category: String = "OMA_ACTION", // OMA_ACTION, SECURITY, BACKUP, OPS_PIPELINE, MODEL_SWITCH, SYSTEM
    val severity: String = "INFO", // INFO, SUCCESS, WARNING, CRITICAL
    val title: String,
    val message: String,
    val actionTarget: String = "OMA", // OMA, OPERATOR, WORKSPACE, AI_OPS, ENTERPRISE
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Auditable, timestamped command execution log tracking every action taken by OMa,
 * Primary Operator, Autonomous DevOps, and Platform Save Engine.
 */
@Entity(
    tableName = "agent_command_logs",
    indices = [Index(value = ["accountId"]), Index(value = ["status"]), Index(value = ["createdAt"])]
)
data class AgentCommandLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long = 0L,
    val projectId: Long = 0L,
    val agentName: String,
    val actionType: String, // PROJECT_CREATE, TASK_CREATE, SNAPSHOT, FILE_PATCH, PLATFORM_SAVE, SYSTEM_AUDIT, etc.
    val commandInput: String = "",
    val target: String = "",
    val status: String, // SUCCESS, FAILED, BLOCKED, ADVISORY
    val detailSummary: String,
    val auditPayload: String = "",
    val durationMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Chronological agent lifecycle and operational status transition log
 * (ONLINE, IDLE, THINKING, EXECUTING, SAVING, COMPLETED, PAUSED, ERROR).
 */
@Entity(
    tableName = "agent_status_logs",
    indices = [Index(value = ["accountId"]), Index(value = ["agentName"]), Index(value = ["createdAt"])]
)
data class AgentStatusLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long = 0L,
    val agentName: String,
    val agentRole: String = "OPERATIONS_MANAGER",
    val previousStatus: String = "IDLE",
    val currentStatus: String, // ONLINE, IDLE, THINKING, EXECUTING, SAVING, COMPLETED, PAUSED, ERROR
    val activeTask: String = "",
    val detail: String = "",
    val createdAt: Long = System.currentTimeMillis()
)



