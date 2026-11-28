package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        EnterpriseAccountEntity::class,
        WorkforceAgentEntity::class,
        WorkspaceProjectEntity::class,
        WorkspaceFileEntity::class,
        OperatorChatMessageEntity::class,
        WorkspaceSnapshotEntity::class,
        AgentRunEntity::class,
        SecurityAuditEntity::class,
        AiOpsPolicyEntity::class,
        ConnectedPlatformEntity::class,
        GitHubAccountEntity::class,
        AutonomousOpsRunEntity::class,
        LocalRuntimeAssetEntity::class,
        AiTraceEventEntity::class,
        BackupExportRecordEntity::class,
        CryptoAuditLedgerEntity::class,
        WorkspaceTaskEntity::class,
        ProjectBoilerplateTemplateEntity::class,
        OmaMemoryEntity::class,
        OmaChatMessageEntity::class,
        OmaNotificationEntity::class,
        AgentCommandLogEntity::class,
        AgentStatusLogEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class SovereignIdeDatabase : RoomDatabase() {
    abstract fun accountDao(): EnterpriseAccountDao
    abstract fun workforceDao(): WorkforceAgentDao
    abstract fun operatorChatDao(): OperatorChatDao
    abstract fun projectDao(): WorkspaceProjectDao
    abstract fun fileDao(): WorkspaceFileDao
    abstract fun snapshotDao(): WorkspaceSnapshotDao
    abstract fun agentRunDao(): AgentRunDao
    abstract fun auditDao(): SecurityAuditDao
    abstract fun aiOpsPolicyDao(): AiOpsPolicyDao
    abstract fun connectedPlatformDao(): ConnectedPlatformDao
    abstract fun gitHubAccountDao(): GitHubAccountDao
    abstract fun autonomousOpsRunDao(): AutonomousOpsRunDao
    abstract fun localRuntimeAssetDao(): LocalRuntimeAssetDao
    abstract fun aiTraceEventDao(): AiTraceEventDao
    abstract fun backupExportRecordDao(): BackupExportRecordDao
    abstract fun cryptoAuditLedgerDao(): CryptoAuditLedgerDao
    abstract fun workspaceTaskDao(): WorkspaceTaskDao
    abstract fun boilerplateTemplateDao(): ProjectBoilerplateTemplateDao
    abstract fun omaMemoryDao(): OmaMemoryDao
    abstract fun omaChatDao(): OmaChatDao
    abstract fun omaNotificationDao(): OmaNotificationDao
    abstract fun agentCommandLogDao(): AgentCommandLogDao
    abstract fun agentStatusLogDao(): AgentStatusLogDao

    companion object {
        @Volatile
        private var INSTANCE: SovereignIdeDatabase? = null

        fun getInstance(context: Context): SovereignIdeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SovereignIdeDatabase::class.java,
                    "aegis_sovereign_ide.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
