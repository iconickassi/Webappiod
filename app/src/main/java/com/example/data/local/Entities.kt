package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "workspace_projects")
data class WorkspaceProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val templateType: String,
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
    val status: String, // PLANNED, APPLIED, REVERTED, FAILED
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "security_audit_logs")
data class SecurityAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val category: String, // EGRESS_BLOCK, EGRESS_ALLOW, WEB_ACCESS, AUTH_FAIL, TOKEN_ROTATE, SNAPSHOT, AGENT_PATCH, SANDBOX
    val actor: String,
    val target: String,
    val verdict: String, // ALLOW, DENY, INFO
    val details: String
)
