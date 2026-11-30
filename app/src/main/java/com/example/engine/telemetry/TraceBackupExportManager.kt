package com.example.engine.telemetry

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.AiTraceEventEntity
import com.example.data.local.AutonomousOpsRunEntity
import com.example.data.local.BackupExportRecordEntity
import com.example.data.local.CryptoAuditLedgerEntity
import com.example.data.local.WorkspaceFileEntity
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.LedgerVerificationReport
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.security.SovereignCryptoVault
import com.example.engine.security.ZeroTrustGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class TraceBackupOutcome(
    val record: BackupExportRecordEntity,
    val archiveFile: File,
    val shareUri: Uri?,
    val summary: String
)

/**
 * WorkManager-backed compressed export engine.
 * Compresses the local Cryptographic Audit Ledger, AI thinking traces, Ops runs, and recent
 * workspace file changes into a verified ZIP bundle, writes it to the local device directory
 * (App Vault + dedicated Samsung SAF folder), and triggers secure external HTTPS transmission
 * every 6 hours (strictly honoring Master Air-Gap and explicit egress authorization).
 * Never exports encrypted or plaintext Git PATs, API tokens, or vault passphrase hashes.
 */
class TraceBackupExportManager(
    private val context: Context,
    private val repository: SovereignIdeRepository
) {
    private val httpClient = OkHttpClient.Builder()
        .addInterceptor(AgentNetworkEgressMonitor.createOkHttpInterceptor("Backup & Trace Relay"))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun exportFullTraceBundle(
        triggerType: String,
        settings: SovereignSettings
    ): TraceBackupOutcome = withContext(Dispatchers.IO) {
        val traces = repository.getRecentAiTracesOnce()
        val accounts = repository.getAccountsOnce()
        val activeAccId = settings.activeAccountId
        val runtimeAssets = repository.getRuntimeAssetsOnce(activeAccId)
        val opsRuns = repository.getOpsRunsForAccountOnce(activeAccId)
        val cryptoLedger = repository.getAllCryptoLedgerAsc()
        val ledgerReport = repository.verifyCryptoAuditLedgerIntegrity()
        val recentFiles = repository.getRecentFilesAcrossProjects(limit = 50)

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val baseName = "aegis_sovereign_backup_$stamp"
        val mdContent = buildMarkdownArchive(
            stamp = stamp,
            settings = settings,
            accountCount = accounts.size,
            runtimeAssetCount = runtimeAssets.size,
            opsRunCount = opsRuns.size,
            ledgerReport = ledgerReport,
            recentFiles = recentFiles,
            traces = traces
        )
        val jsonContent = buildJsonArchive(stamp, settings, traces, opsRuns)
        val ledgerJson = buildCryptoLedgerJson(ledgerReport, cryptoLedger)
        val zipBytes = buildCompressedZipArchive(
            stamp = stamp,
            mdContent = mdContent,
            jsonContent = jsonContent,
            ledgerJson = ledgerJson,
            ledgerReport = ledgerReport,
            recentFiles = recentFiles
        )
        val zipSha256 = SovereignCryptoVault.sha256Hex(Base64.encodeToString(zipBytes, Base64.NO_WRAP))

        // 1. Always write guaranteed local compressed ZIP + readable MD to app Documents/AegisBackups
        val vaultDir = (context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)?.let { File(it, "AegisBackups") }
            ?: File(context.filesDir, "aegis_backups")).apply { mkdirs() }
        val zipFile = File(vaultDir, "$baseName.zip")
        val mdFile = File(vaultDir, "$baseName.md")
        zipFile.writeBytes(zipBytes)
        mdFile.writeText(mdContent, Charsets.UTF_8)

        // 2. Also export compressed ZIP + MD directly to user-selected Samsung SAF folder if linked
        var localStatus = "SAVED_APP_VAULT"
        var localDetails = "${zipFile.name} (${zipBytes.size / 1024} KB)"
        if (settings.samsungBackupFolderUri.isNotBlank()) {
            val safZip = writeBytesToSamsungSafFolder(
                settings.samsungBackupFolderUri,
                "$baseName.zip",
                "application/zip",
                zipBytes
            )
            val safMd = writeBytesToSamsungSafFolder(
                settings.samsungBackupFolderUri,
                "$baseName.md",
                "text/markdown",
                mdContent.toByteArray(Charsets.UTF_8)
            )
            if (safZip && safMd) {
                localStatus = "SAVED_SAMSUNG_SAF"
                localDetails = "${settings.samsungBackupFolderLabel}/$baseName.zip (${zipBytes.size / 1024} KB)"
            }
        }

        // 3. Trigger secure external HTTPS transmission (strictly respecting Air-Gap + explicit egress switch)
        val recipient = settings.backupEmailRecipient.trim().ifBlank { "iconickass@proton.me" }
        val (emailStatus, emailDetail) = attemptSecureExternalTransmission(
            settings = settings,
            recipient = recipient,
            subject = "[Aegis IDE 6h Verified Backup] ${cryptoLedger.size} Ledger Blocks · ${traces.size} Traces · ${recentFiles.size} Files ($stamp)",
            markdownBody = mdContent,
            zipBytes = zipBytes,
            zipSha256 = zipSha256,
            ledgerReport = ledgerReport
        )

        val record = BackupExportRecordEntity(
            triggerType = triggerType,
            traceCount = traces.size,
            localFolderStatus = localStatus,
            localFilePath = zipFile.absolutePath,
            samsungFolderLabel = settings.samsungBackupFolderLabel,
            emailRecipient = recipient,
            emailDeliveryStatus = emailStatus,
            emailDetails = "ZIP SHA ${zipSha256.take(12)} · ${cryptoLedger.size} ledger blocks · ${recentFiles.size} files · $emailDetail"
        )
        val id = repository.recordBackupExport(record)
        repository.logAudit(
            category = "WORKMANAGER_BACKUP",
            actor = triggerType,
            target = recipient,
            verdict = if (emailStatus == "RELAY_SENT" || localStatus.startsWith("SAVED")) "ALLOW" else "INFO",
            details = "Compressed ZIP (${zipBytes.size}B, SHA ${zipSha256.take(12)}) -> $localStatus | External: $emailStatus"
        )
        repository.appendCryptoAudit(
            eventType = "BACKUP_EXPORT",
            actor = triggerType,
            target = localDetails,
            verdict = if (emailStatus == "RELAY_SENT" || localStatus.startsWith("SAVED")) "ALLOW" else "INFO",
            payloadSummary = "Exported compressed ZIP (${zipBytes.size}B, ${cryptoLedger.size} ledger entries, ${recentFiles.size} recent files) -> $emailStatus",
            rawPayloadForHash = "$zipSha256:$localStatus:$emailStatus"
        )

        val shareUri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zipFile)
        }.getOrNull()

        val summary = "ZIP exported ($localDetails) · Ledger ${if (ledgerReport.isIntact) "INTACT" else "CHECK"} · External ($recipient): $emailStatus"
        TraceBackupOutcome(record.copy(id = id), zipFile, shareUri, summary)
    }

    private fun buildCompressedZipArchive(
        stamp: String,
        mdContent: String,
        jsonContent: String,
        ledgerJson: String,
        ledgerReport: LedgerVerificationReport,
        recentFiles: List<WorkspaceFileEntity>
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun addEntry(entryPath: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(entryPath))
                zos.write(bytes)
                zos.closeEntry()
            }

            val manifest = JSONObject()
                .put("exportStamp", stamp)
                .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                .put("ledgerTotalBlocks", ledgerReport.totalEntries)
                .put("ledgerChainIntact", ledgerReport.isIntact)
                .put("ledgerHeadHash", ledgerReport.headHash)
                .put("recentFileChangesIncluded", recentFiles.size)
                .toString(2)

            addEntry("manifest.json", manifest.toByteArray(Charsets.UTF_8))
            addEntry("crypto_audit_ledger.json", ledgerJson.toByteArray(Charsets.UTF_8))
            addEntry("ai_thinking_traces.json", jsonContent.toByteArray(Charsets.UTF_8))
            addEntry("ai_thinking_traces.md", mdContent.toByteArray(Charsets.UTF_8))

            val usedPaths = hashSetOf<String>()
            recentFiles.forEach { file ->
                val clean = ZeroTrustGuard.sanitizeRelativePath(file.relativePath) ?: return@forEach
                val zipPath = "recent_file_changes/project_${file.projectId}/$clean"
                if (usedPaths.add(zipPath)) {
                    addEntry(zipPath, file.content.toByteArray(Charsets.UTF_8))
                }
            }
        }
        return baos.toByteArray()
    }

    private fun writeBytesToSamsungSafFolder(
        treeUriStr: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): Boolean {
        return runCatching {
            val treeUri = Uri.parse(treeUriStr)
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val createdUri = DocumentsContract.createDocument(context.contentResolver, parentDocUri, mimeType, fileName)
                ?: return false
            context.contentResolver.openOutputStream(createdUri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return false
            true
        }.getOrDefault(false)
    }

    private fun attemptSecureExternalTransmission(
        settings: SovereignSettings,
        recipient: String,
        subject: String,
        markdownBody: String,
        zipBytes: ByteArray,
        zipSha256: String,
        ledgerReport: LedgerVerificationReport
    ): Pair<String, String> {
        val relayUrl = settings.backupEmailRelayUrl.trim()
        if (relayUrl.isBlank()) {
            return "READY_FOR_PROTON_SHARE" to "Compressed ZIP saved locally. Tap 'Email Proton' or set an HTTPS relay URL for silent 6h delivery."
        }
        if (settings.airGapEnforced) {
            val msg = "Master Air-Gap is ON; compressed ZIP saved locally, external transmission deferred."
            AgentNetworkEgressMonitor.recordBlockedAttempt("Backup & Trace Relay", relayUrl, msg, method = "POST")
            return "BLOCKED_AIR_GAP" to msg
        }
        if (!settings.allowEmailRelayEgress) {
            val msg = "Authorize HTTPS Relay Egress in Tracing & Backups to enable silent 6h transmission."
            AgentNetworkEgressMonitor.recordBlockedAttempt("Backup & Trace Relay", relayUrl, msg, method = "POST")
            return "BLOCKED_AIR_GAP" to msg
        }
        val uri = runCatching { URI(relayUrl) }.getOrNull()
        val host = uri?.host?.lowercase(Locale.US).orEmpty()
        if (uri == null || uri.scheme?.lowercase(Locale.US) != "https" ||
            host.isBlank() || host == "localhost" || host == "127.0.0.1" || host == "::1" ||
            host.startsWith("169.254.") || host == "metadata.google.internal" ||
            host.endsWith(".local") || ZeroTrustGuard.isRfc1918PrivateIpv4(host)
        ) {
            val msg = "Blocked: External transmission relay must be a valid external https:// endpoint."
            AgentNetworkEgressMonitor.recordBlockedAttempt("Backup & Trace Relay", relayUrl, msg, method = "POST")
            return "FAILED" to msg
        }

        return try {
            val zipB64 = if (zipBytes.size <= 1_500_000) Base64.encodeToString(zipBytes, Base64.NO_WRAP) else ""
            val payload = JSONObject()
                .put("to", recipient)
                .put("subject", subject)
                .put("text", markdownBody.take(120_000))
                .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                .put("source", "Aegis-Sovereign-WorkManager-6H")
                .put("zipSha256", zipSha256)
                .put("zipBytes", zipBytes.size)
                .put("ledgerIntact", ledgerReport.isIntact)
                .put("ledgerHeadHash", ledgerReport.headHash)
                .put("archiveZipBase64", zipB64)
                .toString()
                .toRequestBody(jsonMedia)

            val reqBuilder = Request.Builder()
                .url(relayUrl)
                .header("User-Agent", "Aegis-Sovereign-BackupWorker/3.1")
                .header("X-Aegis-Ledger-Head", ledgerReport.headHash)
                .post(payload)
            if (settings.backupEmailRelayToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${settings.backupEmailRelayToken.trim()}")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { res ->
                if (res.isSuccessful) {
                    "RELAY_SENT" to "Delivered verified ZIP via HTTPS $host -> $recipient (HTTP ${res.code})"
                } else {
                    "FAILED" to "External relay returned HTTP ${res.code}"
                }
            }
        } catch (e: Exception) {
            "FAILED" to "External relay error: ${e.message}"
        }
    }

    private fun buildCryptoLedgerJson(
        report: LedgerVerificationReport,
        entries: List<CryptoAuditLedgerEntity>
    ): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("seq", e.sequenceNumber)
                    .put("timestamp", e.timestamp)
                    .put("accountId", e.accountId)
                    .put("projectId", e.projectId)
                    .put("eventType", e.eventType)
                    .put("actor", e.actor)
                    .put("target", e.target)
                    .put("verdict", e.verdict)
                    .put("payloadSummary", e.payloadSummary)
                    .put("payloadSha256", e.payloadSha256)
                    .put("previousEntryHash", e.previousEntryHash)
                    .put("entryHash", e.entryHash)
            )
        }
        return JSONObject()
            .put("verifiedAt", report.verifiedAt)
            .put("isIntact", report.isIntact)
            .put("totalEntries", report.totalEntries)
            .put("headHash", report.headHash)
            .put("brokenAtSequence", report.brokenAtSequence ?: JSONObject.NULL)
            .put("entries", arr)
            .toString(2)
    }

    private fun buildMarkdownArchive(
        stamp: String,
        settings: SovereignSettings,
        accountCount: Int,
        runtimeAssetCount: Int,
        opsRunCount: Int,
        ledgerReport: LedgerVerificationReport,
        recentFiles: List<WorkspaceFileEntity>,
        traces: List<AiTraceEventEntity>
    ): String {
        val dt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return buildString {
            appendLine("# Aegis Sovereign IDE — Verified Audit Ledger, File Changes & AI Trace Archive")
            appendLine()
            appendLine("- **Export Timestamp:** `$stamp`")
            appendLine("- **Device:** `${Build.MANUFACTURER} ${Build.MODEL}`")
            appendLine("- **Recipient Target:** `${settings.backupEmailRecipient}`")
            appendLine("- **Cryptographic Audit Chain:** `${if (ledgerReport.isIntact) "VERIFIED INTACT" else "INTEGRITY ALERT"}` (${ledgerReport.totalEntries} sealed blocks · Head `${ledgerReport.headHash.take(20)}`)")
            appendLine("- **Recent File Changes Bundled:** `${recentFiles.size}`")
            appendLine("- **Full Thinking Mode:** `${if (settings.fullThinkingEnabled) "ENABLED" else "DISABLED"}` (`${settings.reasoningEffort.name}`)")
            appendLine("- **Accounts:** $accountCount | **Runtime Assets:** $runtimeAssetCount | **DevOps Runs:** $opsRunCount | **AI Traces:** ${traces.size}")
            appendLine()
            appendLine("## Recent Workspace File Changes (${recentFiles.size})")
            recentFiles.take(30).forEach { f ->
                appendLine("- `project#${f.projectId}/${f.relativePath}` (${f.language}, SHA-256 `${f.sha256.take(16)}`, updated `${dt.format(Date(f.updatedAt))}`)")
            }
            appendLine()
            appendLine("## Complete AI Thinking & Execution Transcripts (${traces.size})")
            appendLine()
            traces.forEachIndexed { idx, t ->
                appendLine("### ${idx + 1}. [${t.sourceComponent} / ${t.phase}] ${t.agentName} (${t.modelName})")
                appendLine("- **Time:** `${dt.format(Date(t.createdAt))}` | **Status:** `${t.status}` | **Duration:** `${t.durationMs}ms` | **Est. Tokens:** `${t.estimatedTokens}`")
                if (t.inputPrompt.isNotBlank()) {
                    appendLine("- **Input Prompt:**")
                    appendLine("```text")
                    appendLine(t.inputPrompt.take(2000))
                    appendLine("```")
                }
                if (t.thinkingTrace.isNotBlank()) {
                    appendLine("- **Behind-the-Scenes Thinking Trace:**")
                    appendLine("```text")
                    appendLine(t.thinkingTrace.take(4000))
                    appendLine("```")
                }
                if (t.outputTranscript.isNotBlank()) {
                    appendLine("- **Output Transcript:**")
                    appendLine("```text")
                    appendLine(t.outputTranscript.take(2500))
                    appendLine("```")
                }
                appendLine()
            }
        }
    }

    private fun buildJsonArchive(
        stamp: String,
        settings: SovereignSettings,
        traces: List<AiTraceEventEntity>,
        opsRuns: List<AutonomousOpsRunEntity>
    ): String {
        val traceArr = JSONArray()
        traces.forEach { t ->
            traceArr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("timestamp", t.createdAt)
                    .put("sourceComponent", t.sourceComponent)
                    .put("agentName", t.agentName)
                    .put("modelName", t.modelName)
                    .put("phase", t.phase)
                    .put("inputPrompt", t.inputPrompt)
                    .put("thinkingTrace", t.thinkingTrace)
                    .put("outputTranscript", t.outputTranscript)
                    .put("parametersJson", t.parametersJson)
                    .put("durationMs", t.durationMs)
                    .put("estimatedTokens", t.estimatedTokens)
                    .put("status", t.status)
            )
        }
        val opsArr = JSONArray()
        opsRuns.forEach { r ->
            opsArr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("pipelineType", r.pipelineType)
                    .put("title", r.title)
                    .put("status", r.status)
                    .put("assignedAgent", r.assignedAgent)
                    .put("summary", r.summary)
                    .put("createdAt", r.createdAt)
            )
        }
        return JSONObject()
            .put("exportStamp", stamp)
            .put("recipient", settings.backupEmailRecipient)
            .put("fullThinkingEnabled", settings.fullThinkingEnabled)
            .put("reasoningEffort", settings.reasoningEffort.name)
            .put("model", settings.activeGgufModelName.ifBlank { settings.llmModelName })
            .put("traces", traceArr)
            .put("opsRuns", opsArr)
            .toString(2)
    }

    companion object {
        fun schedulePeriodicBackup(context: Context, enabled: Boolean, intervalHours: Int) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(SovereignBackupWorker.UNIQUE_PERIODIC_WORK_NAME)
                return
            }
            val safeHours = intervalHours.coerceIn(1, 24).toLong()
            val input = Data.Builder()
                .putString(SovereignBackupWorker.KEY_TRIGGER_TYPE, "WORKMANAGER_${safeHours}H")
                .build()
            val request = PeriodicWorkRequestBuilder<SovereignBackupWorker>(safeHours, TimeUnit.HOURS)
                .setInputData(input)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            workManager.enqueueUniquePeriodicWork(
                SovereignBackupWorker.UNIQUE_PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun enqueueImmediateWorkManagerBackup(context: Context) {
            val input = Data.Builder()
                .putString(SovereignBackupWorker.KEY_TRIGGER_TYPE, "WORKMANAGER_NOW")
                .build()
            val oneTime = OneTimeWorkRequestBuilder<SovereignBackupWorker>()
                .setInputData(input)
                .build()
            WorkManager.getInstance(context).enqueue(oneTime)
        }
    }
}
