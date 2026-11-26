package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceProjectDao {
    @Query("SELECT * FROM workspace_projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<WorkspaceProjectEntity>>

    @Query("SELECT * FROM workspace_projects ORDER BY updatedAt DESC")
    suspend fun getAllProjectsOnce(): List<WorkspaceProjectEntity>

    @Query("SELECT * FROM workspace_projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: Long): WorkspaceProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: WorkspaceProjectEntity): Long

    @Query("UPDATE workspace_projects SET updatedAt = :timestamp WHERE id = :projectId")
    suspend fun touchProject(projectId: Long, timestamp: Long = System.currentTimeMillis())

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

    @Query("SELECT * FROM workspace_files WHERE id = :fileId LIMIT 1")
    suspend fun getFileById(fileId: Long): WorkspaceFileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFile(file: WorkspaceFileEntity): Long

    @Update
    suspend fun updateFile(file: WorkspaceFileEntity)

    @Query("DELETE FROM workspace_files WHERE id = :fileId")
    suspend fun deleteFileById(fileId: Long)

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
