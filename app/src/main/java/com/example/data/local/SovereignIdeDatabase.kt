package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WorkspaceProjectEntity::class,
        WorkspaceFileEntity::class,
        WorkspaceSnapshotEntity::class,
        AgentRunEntity::class,
        SecurityAuditEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SovereignIdeDatabase : RoomDatabase() {
    abstract fun projectDao(): WorkspaceProjectDao
    abstract fun fileDao(): WorkspaceFileDao
    abstract fun snapshotDao(): WorkspaceSnapshotDao
    abstract fun agentRunDao(): AgentRunDao
    abstract fun auditDao(): SecurityAuditDao

    companion object {
        @Volatile
        private var INSTANCE: SovereignIdeDatabase? = null

        fun getInstance(context: Context): SovereignIdeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SovereignIdeDatabase::class.java,
                    "aegis_sovereign_ide.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
