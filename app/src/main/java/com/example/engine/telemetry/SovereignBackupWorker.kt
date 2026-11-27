package com.example.engine.telemetry

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.FileSandboxManager
import com.example.data.local.SovereignIdeDatabase
import com.example.data.preferences.SovereignPreferencesRepository
import com.example.data.repository.SovereignIdeRepository

/**
 * WorkManager background worker that compresses project cryptographic audit logs,
 * AI thinking traces, and recent workspace file changes into a verified ZIP archive,
 * exports it to the configured local device directory, and triggers secure external
 * HTTPS relay transmission every 6 hours (strictly honoring Zero-Trust Air-Gap controls).
 */
class SovereignBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val db = SovereignIdeDatabase.getInstance(applicationContext)
            val sandbox = FileSandboxManager(applicationContext)
            val repository = SovereignIdeRepository(db, sandbox)
            val prefs = SovereignPreferencesRepository(applicationContext)
            val settings = prefs.getSettingsOnce()

            val trigger = inputData.getString(KEY_TRIGGER_TYPE) ?: "WORKMANAGER_6H"
            if (trigger == "WORKMANAGER_6H" && !settings.autoBackupEnabled) {
                return Result.success()
            }

            val manager = TraceBackupExportManager(applicationContext, repository)
            manager.exportFullTraceBundle(trigger, settings)
            Result.success()
        }.getOrElse {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK_NAME = "aegis_sovereign_6h_backup"
        const val KEY_TRIGGER_TYPE = "trigger_type"
    }
}
