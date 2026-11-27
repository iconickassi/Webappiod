package com.example.engine.telemetry

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.example.data.local.BackupExportRecordEntity
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.security.ZeroTrustGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class TraceBackupOutcome(
    val record: BackupExportRecordEntity,
    val archiveFile: File,
    val shareUri: Uri?,
    val summary: String
)

/**
 * Exports full behind-the-scenes AI thinking traces, prompts, transcripts, DevOps runs,
 * and runtime configuration to:
 * 1) Dedicated local Samsung phone folder (SAF OpenDocumentTree + guaranteed app Documents/AegisBackups vault)
 * 2) Configured recipient email (default: iconickass@proton.me) via optional HTTPS Email Relay
 *    OR 1-tap FileProvider share to Proton Mail.
 * Strictly strips/never exports API tokens or PATs.
 */
class TraceBackupExportManager(
    private val context: Context,
    private val repository: SovereignIdeRepository
) {
    private val httpClient = OkHttpClient.Builder()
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

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val baseName = "aegis_ai_traces_$stamp"
        val mdContent = buildMarkdownArchive(stamp, settings, accounts.size, runtimeAssets.size, opsRuns.size, traces)
        val jsonContent = buildJsonArchive(stamp, settings, traces, opsRuns)

        // 1. Always write guaranteed local copy to app-accessible Documents/AegisBackups (or filesDir/aegis_backups)
        val vaultDir = (context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)?.let { File(it, "AegisBackups") }
            ?: File(context.filesDir, "aegis_backups")).apply { mkdirs() }
        val mdFile = File(vaultDir, "$baseName.md")
        val jsonFile = File(vaultDir, "$baseName.json")
        mdFile.writeText(mdContent, Charsets.UTF_8)
        jsonFile.writeText(jsonContent, Charsets.UTF_8)

        // 2. Also write directly to user-selected Dedicated Samsung Phone Folder via SAF OpenDocumentTree if configured
        var localStatus = "SAVED_APP_VAULT"
        var localDetails = mdFile.absolutePath
        if (settings.samsungBackupFolderUri.isNotBlank()) {
            val safWrite = writeToSamsungSafFolder(settings.samsungBackupFolderUri, "$baseName.md", "text/markdown", mdContent)
            val safJson = writeToSamsungSafFolder(settings.samsungBackupFolderUri, "$baseName.json", "application/json", jsonContent)
            if (safWrite && safJson) {
                localStatus = "SAVED_SAMSUNG_SAF"
                localDetails = "${settings.samsungBackupFolderLabel}/$baseName.md (+ .json)"
            }
        }

        // 3. Automated email relay dispatch to iconickass@proton.me (or ready for 1-tap Proton Mail share)
        val recipient = settings.backupEmailRecipient.trim().ifBlank { "iconickass@proton.me" }
        val (emailStatus, emailDetail) = attemptEmailRelayDispatch(
            settings = settings,
            recipient = recipient,
            subject = "[Aegis IDE 6h Trace Backup] ${traces.size} AI Trace Events ($stamp)",
            markdownBody = mdContent,
            jsonPayload = jsonContent
        )

        val record = BackupExportRecordEntity(
            triggerType = triggerType,
            traceCount = traces.size,
            localFolderStatus = localStatus,
            localFilePath = mdFile.absolutePath,
            samsungFolderLabel = settings.samsungBackupFolderLabel,
            emailRecipient = recipient,
            emailDeliveryStatus = emailStatus,
            emailDetails = emailDetail
        )
        val id = repository.recordBackupExport(record)
        repository.logAudit(
            category = "TRACE_BACKUP",
            actor = triggerType,
            target = recipient,
            verdict = if (emailStatus == "RELAY_SENT" || localStatus.startsWith("SAVED")) "ALLOW" else "INFO",
            details = "Exported ${traces.size} traces -> $localStatus | Email: $emailStatus ($emailDetail)"
        )

        val shareUri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", mdFile)
        }.getOrNull()

        val summary = "Exported ${traces.size} trace(s) to $localDetails | Email ($recipient): $emailStatus"
        TraceBackupOutcome(record.copy(id = id), mdFile, shareUri, summary)
    }

    private fun writeToSamsungSafFolder(
        treeUriStr: String,
        fileName: String,
        mimeType: String,
        content: String
    ): Boolean {
        return runCatching {
            val treeUri = Uri.parse(treeUriStr)
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val createdUri = DocumentsContract.createDocument(context.contentResolver, parentDocUri, mimeType, fileName)
                ?: return false
            context.contentResolver.openOutputStream(createdUri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return false
            true
        }.getOrDefault(false)
    }

    private fun attemptEmailRelayDispatch(
        settings: SovereignSettings,
        recipient: String,
        subject: String,
        markdownBody: String,
        jsonPayload: String
    ): Pair<String, String> {
        val relayUrl = settings.backupEmailRelayUrl.trim()
        if (relayUrl.isBlank()) {
            return "READY_FOR_PROTON_SHARE" to "Saved locally. Tap 'Share to Proton Mail' or add an HTTPS email relay for silent 6h delivery."
        }
        if (settings.airGapEnforced) {
            return "BLOCKED_AIR_GAP" to "Master Air-Gap is ON; local backup saved, email relay deferred."
        }
        if (!settings.allowEmailRelayEgress) {
            return "BLOCKED_AIR_GAP" to "Authorize Email Relay Egress in Tracing & Backups to enable silent 6h delivery."
        }
        val uri = runCatching { URI(relayUrl) }.getOrNull()
        val host = uri?.host?.lowercase(Locale.US).orEmpty()
        if (uri == null || uri.scheme?.lowercase(Locale.US) != "https" ||
            host.isBlank() || host == "localhost" || host == "127.0.0.1" || host == "::1" ||
            host.startsWith("169.254.") || host == "metadata.google.internal" ||
            host.endsWith(".local") || ZeroTrustGuard.isRfc1918PrivateIpv4(host)
        ) {
            return "FAILED" to "Blocked: Email relay must be a valid external https:// endpoint."
        }

        return try {
            val payload = JSONObject()
                .put("to", recipient)
                .put("subject", subject)
                .put("text", markdownBody.take(180_000))
                .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                .put("source", "Aegis-Sovereign-IDE")
                .put("archiveJson", jsonPayload.take(180_000))
                .toString()
                .toRequestBody(jsonMedia)

            val reqBuilder = Request.Builder()
                .url(relayUrl)
                .header("User-Agent", "Aegis-Trace-Exporter/3.0")
                .post(payload)
            if (settings.backupEmailRelayToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${settings.backupEmailRelayToken.trim()}")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { res ->
                if (res.isSuccessful) {
                    "RELAY_SENT" to "Delivered via HTTPS relay $host -> $recipient (HTTP ${res.code})"
                } else {
                    "FAILED" to "Email relay returned HTTP ${res.code}"
                }
            }
        } catch (e: Exception) {
            "FAILED" to "Email relay error: ${e.message}"
        }
    }

    private fun buildMarkdownArchive(
        stamp: String,
        settings: SovereignSettings,
        accountCount: Int,
        runtimeAssetCount: Int,
        opsRunCount: Int,
        traces: List<com.example.data.local.AiTraceEventEntity>
    ): String {
        val dt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return buildString {
            appendLine("# Aegis Sovereign IDE — Full AI Thinking, Monitoring & Transcript Archive")
            appendLine()
            appendLine("- **Export Timestamp:** `$stamp`")
            appendLine("- **Device:** `${Build.MANUFACTURER} ${Build.MODEL}`")
            appendLine("- **Recipient Target:** `${settings.backupEmailRecipient}`")
            appendLine("- **Full Thinking Mode:** `${if (settings.fullThinkingEnabled) "ENABLED" else "DISABLED"}` (`${settings.reasoningEffort.name}`)")
            appendLine("- **Active Model Profile:** `${settings.activeGgufModelName.ifBlank { settings.llmModelName }}` (${settings.llmProvider.displayName})")
            appendLine("- **Parameters:** temp=${settings.temperature}, topP=${settings.topP}, topK=${settings.topK}, repeatPenalty=${settings.repeatPenalty}, ctx=${settings.contextWindowTokens}, maxOut=${settings.maxOutputTokens}")
            appendLine("- **Accounts:** $accountCount | **Runtime Assets (.gguf/.py):** $runtimeAssetCount | **DevOps Runs:** $opsRunCount | **AI Trace Events:** ${traces.size}")
            appendLine()
            appendLine("## Master System Prompt")
            appendLine("```")
            appendLine(settings.masterSystemPrompt)
            appendLine("```")
            appendLine()
            appendLine("## Complete AI Thinking & Execution Transcripts (${traces.size})")
            appendLine()
            traces.forEachIndexed { idx, t ->
                appendLine("### ${idx + 1}. [${t.sourceComponent} / ${t.phase}] ${t.agentName} (${t.modelName})")
                appendLine("- **Time:** `${dt.format(Date(t.createdAt))}` | **Status:** `${t.status}` | **Duration:** `${t.durationMs}ms` | **Est. Tokens:** `${t.estimatedTokens}`")
                if (t.inputPrompt.isNotBlank()) {
                    appendLine("- **Input Prompt:**")
                    appendLine("```text")
                    appendLine(t.inputPrompt.take(2500))
                    appendLine("```")
                }
                if (t.thinkingTrace.isNotBlank()) {
                    appendLine("- **Behind-the-Scenes Thinking & Reasoning Trace:**")
                    appendLine("```text")
                    appendLine(t.thinkingTrace.take(5000))
                    appendLine("```")
                }
                if (t.outputTranscript.isNotBlank()) {
                    appendLine("- **Output Transcript:**")
                    appendLine("```text")
                    appendLine(t.outputTranscript.take(3500))
                    appendLine("```")
                }
                appendLine()
            }
        }
    }

    private fun buildJsonArchive(
        stamp: String,
        settings: SovereignSettings,
        traces: List<com.example.data.local.AiTraceEventEntity>,
        opsRuns: List<com.example.data.local.AutonomousOpsRunEntity>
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
        const val BACKUP_JOB_ID = 6042

        fun schedulePeriodicBackup(context: Context, enabled: Boolean, intervalHours: Int) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (!enabled) {
                scheduler.cancel(BACKUP_JOB_ID)
                return
            }
            val safeHours = intervalHours.coerceIn(1, 24).toLong()
            val intervalMs = safeHours * 60L * 60L * 1000L
            val component = ComponentName(context, AegisTraceBackupJobService::class.java)
            val jobInfo = JobInfo.Builder(BACKUP_JOB_ID, component)
                .setPeriodic(intervalMs)
                .setPersisted(true)
                .setRequiresDeviceIdle(false)
                .build()
            scheduler.schedule(jobInfo)
        }
    }
}
