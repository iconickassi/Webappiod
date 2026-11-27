package com.example.engine.telemetry

import android.app.job.JobParameters
import android.app.job.JobService
import com.example.data.local.FileSandboxManager
import com.example.data.local.SovereignIdeDatabase
import com.example.data.preferences.SovereignPreferencesRepository
import com.example.data.repository.SovereignIdeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Native Android JobService running on the user's configured 6-hour periodic schedule
 * to archive all AI thinking/monitoring transcripts into the dedicated local Samsung folder
 * and dispatch to iconickass@proton.me when an HTTPS email relay is authorized.
 */
class AegisTraceBackupJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        serviceScope.launch {
            try {
                val db = SovereignIdeDatabase.getInstance(applicationContext)
                val sandbox = FileSandboxManager(applicationContext)
                val repo = SovereignIdeRepository(db, sandbox)
                val prefs = SovereignPreferencesRepository(applicationContext)
                val settings = prefs.getSettingsOnce()
                if (settings.autoBackupEnabled) {
                    val exporter = TraceBackupExportManager(applicationContext, repo)
                    exporter.exportFullTraceBundle("SCHEDULED_6H", settings)
                }
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        serviceScope.cancel()
        return true
    }
}
