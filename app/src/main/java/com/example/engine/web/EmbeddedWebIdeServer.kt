package com.example.engine.web

import android.os.Build
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.ai.AutonomousAgentEngine
import com.example.engine.ai.UploadedAttachment
import com.example.engine.ide.SovereignTerminalEngine
import com.example.engine.integrations.AutonomousDevOpsEngine
import com.example.engine.integrations.GitHubIntegrationClient
import com.example.engine.integrations.GitHubResult
import com.example.engine.integrations.OpsPipelinePlaybook
import com.example.engine.security.ZeroTrustGuard
import com.example.engine.telemetry.TraceBackupExportManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

data class WebRequestLog(
    val timestamp: Long = System.currentTimeMillis(),
    val method: String,
    val path: String,
    val remoteIp: String,
    val statusCode: Int
)

data class WebServerState(
    val isRunning: Boolean = false,
    val port: Int = 8443,
    val bindLan: Boolean = false,
    val loopbackUrl: String = "http://127.0.0.1:8443",
    val lanUrl: String? = null,
    val sessionToken: String = ZeroTrustGuard.generateSessionToken(),
    val totalRequests: Int = 0,
    val blockedRequests: Int = 0,
    val lastError: String? = null,
    val recentRequests: List<WebRequestLog> = emptyList()
) {
    val instantAccessUrl: String
        get() = "$loopbackUrl/#token=$sessionToken"

    val instantLanUrl: String?
        get() = lanUrl?.let { "$it/#token=$sessionToken" }
}

/**
 * Production-grade embedded HTTP/1.1 Enterprise Web App & IDE Server running locally on Android.
 * Enforces constant-time 256-bit Bearer authentication on every /api endpoint, per-IP rate limiting,
 * strict CSP/nosniff headers, and zero wildcard CORS.
 */
class EmbeddedWebIdeServer(
    private val repository: SovereignIdeRepository,
    private val agentEngine: AutonomousAgentEngine,
    private val terminalEngine: SovereignTerminalEngine,
    private val githubClient: GitHubIntegrationClient,
    private val devOpsEngine: AutonomousDevOpsEngine,
    private val traceBackupManager: TraceBackupExportManager,
    private val settingsProvider: () -> SovereignSettings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val rateWindow = ConcurrentHashMap<String, MutableList<Long>>()
    private val maxRequestsPerMinute = 200
    private val maxBodyBytes = 3 * 1024 * 1024

    private val _state = MutableStateFlow(
        WebServerState(lanUrl = ZeroTrustGuard.detectLocalLanIpv4()?.let { "http://$it:8443" })
    )
    val state: StateFlow<WebServerState> = _state.asStateFlow()

    fun start(port: Int, bindLan: Boolean) {
        stop()
        val safePort = port.coerceIn(1024, 65535)
        try {
            val bindAddr = if (bindLan) InetAddress.getByName("0.0.0.0") else InetAddress.getByName("127.0.0.1")
            val socket = ServerSocket(safePort, 32, bindAddr)
            serverSocket = socket
            val lanIp = ZeroTrustGuard.detectLocalLanIpv4()
            _state.update {
                it.copy(
                    isRunning = true,
                    port = safePort,
                    bindLan = bindLan,
                    loopbackUrl = "http://127.0.0.1:$safePort",
                    lanUrl = if (bindLan && lanIp != null) "http://$lanIp:$safePort" else null,
                    lastError = null
                )
            }
            scope.launch {
                repository.logAudit(
                    category = "WEB_ACCESS",
                    actor = "WEB_SERVER",
                    target = if (bindLan) "0.0.0.0:$safePort" else "127.0.0.1:$safePort",
                    verdict = "ALLOW",
                    details = "Embedded Enterprise Web App server online"
                )
            }
            acceptJob = scope.launch {
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleClient(client) }
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(isRunning = false, lastError = "Port $safePort unavailable: ${e.message}") }
        }
    }

    fun stop(reason: String = "Stopped by user") {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        val wasRunning = _state.value.isRunning
        _state.update { it.copy(isRunning = false) }
        if (wasRunning) {
            scope.launch {
                repository.logAudit("WEB_ACCESS", "WEB_SERVER", "port:${_state.value.port}", "INFO", reason)
            }
        }
    }

    fun rotateToken(): String {
        val next = ZeroTrustGuard.generateSessionToken()
        _state.update { it.copy(sessionToken = next) }
        scope.launch {
            repository.logAudit("TOKEN_ROTATE", "IDE_USER", "web_session_token", "ALLOW", "Rotated 256-bit Bearer token")
        }
        return next
    }

    fun emergencyKillSwitch() {
        rotateToken()
        stop(reason = "EMERGENCY KILL SWITCH ACTIVATED")
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 10_000
            val remoteIp = client.inetAddress?.hostAddress ?: "unknown"
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()
            val request = parseHttpRequest(input) ?: return

            if (!checkRateLimit(remoteIp)) {
                sendResponse(output, 429, "application/json", """{"error":"Rate limit exceeded"}""")
                recordRequest(request.method, request.path, remoteIp, 429, blocked = true)
                return
            }

            if (request.method == "GET" && (request.path == "/" || request.path == "/index.html")) {
                val html = WebIdeHtmlBundle.renderHtml(settingsProvider().design)
                sendResponse(output, 200, "text/html; charset=utf-8", html)
                recordRequest(request.method, request.path, remoteIp, 200, blocked = false)
                return
            }

            if (request.path.startsWith("/api/")) {
                val authHeader = request.headers["authorization"].orEmpty()
                val provided = if (authHeader.startsWith("Bearer ", ignoreCase = true)) authHeader.substring(7).trim() else null
                if (!ZeroTrustGuard.verifyTokenConstantTime(provided, _state.value.sessionToken)) {
                    repository.logAudit("AUTH_FAIL", remoteIp, request.path, "DENY", "Rejected unauthorized Web App API call")
                    sendResponse(output, 401, "application/json", """{"error":"Unauthorized: valid Bearer token required"}""")
                    recordRequest(request.method, request.path, remoteIp, 401, blocked = true)
                    return
                }
                val (status, jsonBody) = routeApiRequest(request)
                sendResponse(output, status, "application/json; charset=utf-8", jsonBody)
                recordRequest(request.method, request.path, remoteIp, status, blocked = status >= 400)
                return
            }

            sendResponse(output, 404, "application/json", """{"error":"Not found"}""")
            recordRequest(request.method, request.path, remoteIp, 404, blocked = false)
        }
    }

    private suspend fun routeApiRequest(req: ParsedHttpRequest): Pair<Int, String> {
        return try {
            val settings = settingsProvider()
            when {
                req.method == "GET" && req.path == "/api/status" -> {
                    val d = settings.design
                    val themeObj = JSONObject()
                        .put("primary", d.primaryHex)
                        .put("secondary", d.secondaryHex)
                        .put("canvas", d.canvasHex)
                        .put("surface", d.surfaceHex)
                        .put("accent", d.accentHex)
                    val obj = JSONObject()
                        .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                        .put("mode", if (settings.airGapEnforced) "AIR-GAPPED" else "HYBRID ZERO-TRUST")
                        .put("provider", settings.llmProvider.displayName)
                        .put("theme", themeObj)
                    200 to obj.toString()
                }

                req.method == "GET" && req.path == "/api/accounts" -> {
                    val accounts = repository.getAccountsOnce()
                    val arr = JSONArray()
                    accounts.forEach { a ->
                        arr.put(JSONObject().put("id", a.id).put("orgName", a.orgName).put("tier", a.tierLabel))
                    }
                    200 to JSONObject().put("accounts", arr).toString()
                }

                req.method == "GET" && req.path == "/api/projects" -> {
                    val accountId = req.query["accountId"]?.toLongOrNull() ?: settings.activeAccountId
                    val projects = repository.getProjectsForAccountOnce(accountId)
                    val arr = JSONArray()
                    projects.forEach { p ->
                        arr.put(JSONObject().put("id", p.id).put("name", p.name).put("githubRepo", p.githubRepo))
                    }
                    200 to JSONObject().put("projects", arr).toString()
                }

                req.method == "GET" && req.path == "/api/chat" -> {
                    val projectId = req.query["projectId"]?.toLongOrNull() ?: return 400 to """{"error":"Missing projectId"}"""
                    repository.getProjectById(projectId) ?: return 404 to """{"error":"Project not found"}"""
                    200 to JSONObject().put("messages", buildChatJson(projectId)).toString()
                }

                req.method == "GET" && req.path == "/api/files" -> {
                    val projectId = req.query["projectId"]?.toLongOrNull() ?: return 400 to """{"error":"Missing projectId"}"""
                    val files = repository.getFilesOnce(projectId)
                    val arr = JSONArray()
                    files.forEach { f ->
                        arr.put(JSONObject().put("path", f.relativePath).put("language", f.language).put("sha256", f.sha256))
                    }
                    200 to JSONObject().put("files", arr).toString()
                }

                req.method == "GET" && req.path == "/api/file" -> {
                    val projectId = req.query["projectId"]?.toLongOrNull() ?: return 400 to """{"error":"Missing projectId"}"""
                    val path = req.query["path"] ?: return 400 to """{"error":"Missing path"}"""
                    val file = repository.getFileByPath(projectId, path) ?: return 404 to """{"error":"File not found"}"""
                    200 to JSONObject()
                        .put("path", file.relativePath)
                        .put("language", file.language)
                        .put("content", file.content)
                        .put("sha256", file.sha256)
                        .toString()
                }

                (req.method == "PUT" || req.method == "POST") && req.path == "/api/file" -> {
                    val body = JSONObject(req.body)
                    val projectId = body.optLong("projectId", -1L)
                    val path = body.optString("path", "")
                    val content = body.optString("content", "")
                    if (projectId <= 0 || ZeroTrustGuard.sanitizeRelativePath(path) == null) {
                        return 400 to """{"error":"Invalid projectId or unsafe file path"}"""
                    }
                    val saved = repository.saveFile(projectId, path, content, actor = "WEB_APP")
                    200 to JSONObject().put("path", saved.relativePath).put("sha256", saved.sha256).toString()
                }

                req.method == "POST" && req.path == "/api/command" -> {
                    val body = JSONObject(req.body)
                    val projectId = body.optLong("projectId", -1L)
                    val command = body.optString("command", "")
                    if (projectId <= 0) return 400 to """{"error":"Invalid projectId"}"""
                    val url = _state.value.lanUrl ?: _state.value.loopbackUrl
                    val result = terminalEngine.execute(command, projectId, settings, url)
                    200 to JSONObject().put("output", result.output).put("isError", result.isError).toString()
                }

                req.method == "POST" && req.path == "/api/agent" -> {
                    val body = JSONObject(req.body)
                    val accountId = body.optLong("accountId", settings.activeAccountId)
                    val projectId = body.optLong("projectId", -1L)
                    val prompt = body.optString("prompt", "")
                    val activePath = body.optString("activePath").ifBlank { null }
                    if (projectId <= 0 || prompt.isBlank()) return 400 to """{"error":"projectId and prompt required"}"""
                    val attList = mutableListOf<UploadedAttachment>()
                    val attArr = body.optJSONArray("attachments") ?: JSONArray()
                    for (i in 0 until attArr.length()) {
                        val o = attArr.getJSONObject(i)
                        val rawName = o.optString("fileName").replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "upload_$i.txt" }
                        val rawPath = o.optString("workspacePath").ifBlank { "uploads/$rawName" }
                        val safePath = ZeroTrustGuard.sanitizeRelativePath(rawPath) ?: "uploads/$rawName"
                        attList.add(
                            UploadedAttachment(
                                fileName = rawName,
                                mimeType = o.optString("mimeType", "text/plain"),
                                sizeBytes = o.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                                textSnippet = o.optString("textSnippet").take(12_000),
                                workspacePath = safePath
                            )
                        )
                    }
                    val workforce = repository.getWorkforceOnce(accountId)
                    val res = agentEngine.executeOperatorCommand(accountId, projectId, prompt, attList, activePath, workforce, settings)
                    200 to JSONObject().put("summary", res.entity.text).put("patches", res.patches.size).toString()
                }

                req.method == "POST" && req.path == "/api/github/push" -> {
                    val body = JSONObject(req.body)
                    val projectId = body.optLong("projectId", -1L)
                    val project = repository.getProjectById(projectId) ?: return 404 to """{"error":"Project not found"}"""
                    if (project.githubRepo.isBlank()) {
                        return 400 to """{"error":"Link a GitHub repository in Enterprise > GitHub & Deploy first."}"""
                    }
                    val dedicatedGh = repository.resolveGitHubAccountForProject(project.accountId, projectId)
                    val files = repository.getFilesOnce(projectId)
                    when (val r = githubClient.pushWorkspaceToGitHub(settings, projectId, project.githubRepo, project.githubBranch, files, "Aegis Web App Push", account = dedicatedGh)) {
                        is GitHubResult.Success -> 200 to JSONObject().put("message", r.message).toString()
                        is GitHubResult.BlockedByZeroTrust -> 403 to JSONObject().put("error", r.reason).toString()
                        is GitHubResult.Error -> 400 to JSONObject().put("error", r.message).toString()
                    }
                }

                req.method == "GET" && req.path == "/api/preview" -> {
                    val projectId = req.query["projectId"]?.toLongOrNull() ?: return 400 to """{"error":"Missing projectId"}"""
                    val files = repository.getFilesOnce(projectId)
                    val bundled = bundleHtmlPreview(files.associate { it.relativePath to it.content })
                    200 to JSONObject().put("html", bundled).toString()
                }

                req.method == "GET" && req.path == "/api/ops/overview" -> {
                    val accountId = req.query["accountId"]?.toLongOrNull() ?: settings.activeAccountId
                    val policy = repository.getOrCreateAiOpsPolicy(accountId)
                    val platforms = repository.getConnectedPlatformsOnce(accountId)
                    val runs = repository.getOpsRunsForAccountOnce(accountId)
                    val platArr = JSONArray()
                    platforms.forEach { p ->
                        // Never return raw apiToken over HTTP responses
                        platArr.put(
                            JSONObject()
                                .put("id", p.id)
                                .put("name", p.name)
                                .put("platformType", p.platformType)
                                .put("environment", p.environmentLabel)
                                .put("enabled", p.enabled)
                                .put("autoDeployOnPush", p.autoDeployOnPush)
                                .put("hasToken", p.apiToken.isNotBlank())
                                .put("lastStatus", p.lastStatus)
                                .put("lastStatusMessage", p.lastStatusMessage)
                        )
                    }
                    val runArr = JSONArray()
                    runs.take(20).forEach { r ->
                        runArr.put(
                            JSONObject()
                                .put("id", r.id)
                                .put("pipelineType", r.pipelineType)
                                .put("title", r.title)
                                .put("status", r.status)
                                .put("assignedAgent", r.assignedAgent)
                                .put("targetRepo", r.targetRepo)
                                .put("targetBranch", r.targetBranch)
                                .put("summary", r.summary)
                        )
                    }
                    val policyObj = JSONObject()
                        .put("autonomyMode", policy.autonomyMode)
                        .put("requireSecurityAuditGate", policy.requireSecurityAuditGate)
                        .put("requirePreDeploySnapshot", policy.requirePreDeploySnapshot)
                        .put("enforcePrForProtectedBranches", policy.enforcePrForProtectedBranches)
                        .put("protectedBranches", policy.protectedBranchesCsv)
                        .put("opsLeadAgent", policy.opsLeadAgentName)
                    val ghAccounts = repository.getGitHubAccountsOnce(accountId)
                    val ghArr = JSONArray()
                    ghAccounts.forEach { g ->
                        // Strictly omit personalAccessToken over HTTP responses
                        ghArr.put(
                            JSONObject()
                                .put("id", g.id)
                                .put("label", g.label)
                                .put("username", g.username)
                                .put("defaultOwner", g.defaultOwner)
                                .put("verifiedLogin", g.verifiedLogin)
                                .put("allowEgress", g.allowEgress)
                                .put("lastStatus", g.lastStatus)
                                .put("hasToken", g.personalAccessToken.isNotBlank())
                        )
                    }
                    200 to JSONObject()
                        .put("policy", policyObj)
                        .put("githubAccounts", ghArr)
                        .put("platforms", platArr)
                        .put("runs", runArr)
                        .toString()
                }

                req.method == "POST" && req.path == "/api/ops/run" -> {
                    val body = JSONObject(req.body)
                    val projectId = body.optLong("projectId", -1L)
                    val playbookCode = body.optString("playbook", OpsPipelinePlaybook.FEATURE_PR_SHIP.code)
                    val repo = body.optString("repo").ifBlank { null }
                    val branch = body.optString("branch").ifBlank { null }
                    val commitMsg = body.optString("commitMessage", "Aegis Web Bridge Autonomous Ops")
                    if (projectId <= 0) return 400 to """{"error":"Valid projectId required"}"""
                    val project = repository.getProjectById(projectId) ?: return 404 to """{"error":"Project not found"}"""
                    val playbook = OpsPipelinePlaybook.entries.find { it.code == playbookCode }
                        ?: return 400 to """{"error":"Unknown ops playbook: $playbookCode"}"""
                    val workforce = repository.getWorkforceOnce(project.accountId)
                    val result = devOpsEngine.launchPlaybook(
                        accountId = project.accountId,
                        projectId = projectId,
                        playbook = playbook,
                        initiatedBy = "WEB_BRIDGE",
                        repoOverride = repo,
                        branchOverride = branch,
                        commitMessage = commitMsg,
                        workforce = workforce,
                        settings = settings
                    )
                    200 to JSONObject()
                        .put("runId", result.entity.id)
                        .put("status", result.entity.status)
                        .put("summary", result.entity.summary)
                        .put("stages", result.stages.size)
                        .toString()
                }

                req.method == "POST" && req.path == "/api/ops/approve" -> {
                    val body = JSONObject(req.body)
                    val runId = body.optLong("runId", -1L)
                    val approve = body.optBoolean("approve", true)
                    if (runId <= 0) return 400 to """{"error":"Valid runId required"}"""
                    val existing = repository.getOpsRunById(runId) ?: return 404 to """{"error":"Ops run not found"}"""
                    val result = if (approve) {
                        devOpsEngine.approveAndExecuteRun(runId, repository.getWorkforceOnce(existing.accountId), settings)
                    } else {
                        devOpsEngine.rejectRun(runId)
                    } ?: return 404 to """{"error":"Ops run not found"}"""
                    200 to JSONObject()
                        .put("runId", result.entity.id)
                        .put("status", result.entity.status)
                        .put("summary", result.entity.summary)
                        .toString()
                }

                req.method == "GET" && req.path == "/api/traces" -> {
                    val traces = repository.getRecentAiTracesOnce()
                    val traceArr = JSONArray()
                    traces.take(80).forEach { t ->
                        traceArr.put(
                            JSONObject()
                                .put("id", t.id)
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
                                .put("createdAt", t.createdAt)
                        )
                    }
                    val backups = repository.getBackupExportsOnce()
                    val backupArr = JSONArray()
                    backups.take(15).forEach { b ->
                        backupArr.put(
                            JSONObject()
                                .put("id", b.id)
                                .put("triggerType", b.triggerType)
                                .put("traceCount", b.traceCount)
                                .put("localFolderStatus", b.localFolderStatus)
                                .put("samsungFolderLabel", b.samsungFolderLabel)
                                .put("emailRecipient", b.emailRecipient)
                                .put("emailDeliveryStatus", b.emailDeliveryStatus)
                                .put("createdAt", b.createdAt)
                        )
                    }
                    // Strictly omit backupEmailRelayToken and other secrets
                    val backupStatus = JSONObject()
                        .put("autoBackupEnabled", settings.autoBackupEnabled)
                        .put("intervalHours", settings.backupIntervalHours)
                        .put("emailRecipient", settings.backupEmailRecipient)
                        .put("samsungFolderLabel", settings.samsungBackupFolderLabel)
                        .put("fullThinkingEnabled", settings.fullThinkingEnabled)
                        .put("reasoningEffort", settings.reasoningEffort.name)
                        .put("recentBackups", backupArr)
                    200 to JSONObject()
                        .put("traces", traceArr)
                        .put("backupStatus", backupStatus)
                        .toString()
                }

                req.method == "POST" && req.path == "/api/traces/export" -> {
                    val outcome = traceBackupManager.exportFullTraceBundle("WEB_EXPORT", settings)
                    200 to JSONObject()
                        .put("summary", outcome.summary)
                        .put("traceCount", outcome.record.traceCount)
                        .put("localFolderStatus", outcome.record.localFolderStatus)
                        .put("emailDeliveryStatus", outcome.record.emailDeliveryStatus)
                        .put("emailRecipient", outcome.record.emailRecipient)
                        .toString()
                }

                req.method == "GET" && req.path == "/api/runtime" -> {
                    val accountId = req.query["accountId"]?.toLongOrNull() ?: settings.activeAccountId
                    val assets = repository.getRuntimeAssetsOnce(accountId)
                    val assetArr = JSONArray()
                    assets.forEach { a ->
                        assetArr.put(
                            JSONObject()
                                .put("id", a.id)
                                .put("fileName", a.fileName)
                                .put("assetType", a.assetType)
                                .put("sizeBytes", a.sizeBytes)
                                .put("metadataSummary", a.metadataSummary)
                                .put("detectedSymbols", a.detectedSymbols)
                                .put("isActive", a.isActive)
                                .put("autoConfigured", a.autoConfigured)
                        )
                    }
                    val aiParams = JSONObject()
                        .put("provider", settings.llmProvider.displayName)
                        .put("modelName", settings.activeGgufModelName.ifBlank { settings.llmModelName })
                        .put("activeGgufModelName", settings.activeGgufModelName)
                        .put("temperature", settings.temperature)
                        .put("topP", settings.topP)
                        .put("topK", settings.topK)
                        .put("repeatPenalty", settings.repeatPenalty)
                        .put("contextWindowTokens", settings.contextWindowTokens)
                        .put("maxOutputTokens", settings.maxOutputTokens)
                        .put("gpuOffloadLayers", settings.gpuOffloadLayers)
                        .put("cpuThreads", settings.cpuThreads)
                        .put("fullThinkingEnabled", settings.fullThinkingEnabled)
                        .put("reasoningEffort", settings.reasoningEffort.name)
                    200 to JSONObject()
                        .put("assets", assetArr)
                        .put("aiParams", aiParams)
                        .toString()
                }

                req.method == "POST" && req.path == "/api/auto-setup" -> {
                    val defaultAccId = repository.ensureEnterpriseSeedData()
                    val accounts = repository.getAccountsOnce()
                    val targetAccId = if (accounts.any { it.id == settings.activeAccountId }) settings.activeAccountId else defaultAccId
                    val projects = repository.getProjectsForAccountOnce(targetAccId)
                    val workforce = repository.getWorkforceOnce(targetAccId)
                    val ledger = repository.verifyCryptoAuditLedgerIntegrity()
                    val summary = "AI Auto-Setup complete: ${projects.size} workspace(s), ${workforce.count { it.enabled }} active agent(s), SHA-256 ledger ${if (ledger.isIntact) "INTACT" else "CHECK"}, Web URL live at ${_state.value.loopbackUrl}."
                    repository.logAudit("AUTO_SETUP", "OMA_AI", _state.value.loopbackUrl, "ALLOW", summary)
                    200 to JSONObject()
                        .put("ok", true)
                        .put("accountId", targetAccId)
                        .put("projectCount", projects.size)
                        .put("activeAgents", workforce.count { it.enabled })
                        .put("ledgerIntact", ledger.isIntact)
                        .put("webUrl", _state.value.loopbackUrl)
                        .put("summary", summary)
                        .toString()
                }

                else -> 404 to """{"error":"Unknown API route"}"""
            }
        } catch (e: SecurityException) {
            403 to JSONObject().put("error", e.message ?: "Forbidden").toString()
        } catch (e: Exception) {
            500 to JSONObject().put("error", e.message ?: "Internal server error").toString()
        }
    }

    private suspend fun buildChatJson(projectId: Long): JSONArray {
        val arr = JSONArray()
        val list = repository.getOperatorMessagesOnce(projectId)
        list.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("role", m.senderRole)
                    .put("text", m.text)
                    .put("provider", m.providerLabel)
            )
        }
        return arr
    }

    private fun checkRateLimit(ip: String): Boolean {
        val now = System.currentTimeMillis()
        val list = rateWindow.computeIfAbsent(ip) { mutableListOf() }
        synchronized(list) {
            list.removeAll { now - it > 60_000L }
            if (list.size >= maxRequestsPerMinute) return false
            list.add(now)
            return true
        }
    }

    private fun recordRequest(method: String, path: String, ip: String, status: Int, blocked: Boolean) {
        _state.update { s ->
            val updated = (listOf(WebRequestLog(method = method, path = path, remoteIp = ip, statusCode = status)) + s.recentRequests).take(25)
            s.copy(
                totalRequests = s.totalRequests + 1,
                blockedRequests = s.blockedRequests + if (blocked) 1 else 0,
                recentRequests = updated
            )
        }
    }

    private fun sendResponse(out: java.io.OutputStream, status: Int, contentType: String, body: String) {
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            429 -> "Too Many Requests"
            else -> "Internal Server Error"
        }
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("Cache-Control: no-store\r\n")
            append("Content-Security-Policy: default-src 'self' 'unsafe-inline'; connect-src 'self'; img-src 'self' data:; frame-src 'self' data:;\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.UTF_8))
        out.write(bodyBytes)
        out.flush()
    }

    private data class ParsedHttpRequest(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val body: String
    )

    private fun parseHttpRequest(input: BufferedInputStream): ParsedHttpRequest? {
        val headerBuf = ByteArrayOutputStream()
        var matched = 0
        while (headerBuf.size() < 16_384) {
            val b = input.read()
            if (b == -1) return null
            headerBuf.write(b)
            matched = when {
                matched == 0 && b == '\r'.code -> 1
                matched == 1 && b == '\n'.code -> 2
                matched == 2 && b == '\r'.code -> 3
                matched == 3 && b == '\n'.code -> 4
                else -> 0
            }
            if (matched == 4) break
        }
        val lines = headerBuf.toString(Charsets.UTF_8.name()).split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val reqParts = lines[0].split(' ')
        if (reqParts.size < 2) return null
        val method = reqParts[0].uppercase()
        val rawTarget = reqParts[1]
        val pathPart = rawTarget.substringBefore('?')
        val queryStr = rawTarget.substringAfter('?', "")
        val queryMap = mutableMapOf<String, String>()
        if (queryStr.isNotEmpty()) {
            queryStr.split('&').forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    queryMap[URLDecoder.decode(pair.substring(0, idx), "UTF-8")] =
                        URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                }
            }
        }
        val headers = mutableMapOf<String, String>()
        lines.drop(1).forEach { line ->
            val colon = line.indexOf(':')
            if (colon > 0) headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
        }
        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, maxBodyBytes) ?: 0
        val bodyBytes = ByteArray(contentLength)
        var readSoFar = 0
        while (readSoFar < contentLength) {
            val n = input.read(bodyBytes, readSoFar, contentLength - readSoFar)
            if (n <= 0) break
            readSoFar += n
        }
        return ParsedHttpRequest(method, pathPart, queryMap, headers, String(bodyBytes, 0, readSoFar, Charsets.UTF_8))
    }

    companion object {
        fun bundleHtmlPreview(filesByPath: Map<String, String>): String {
            val entry = filesByPath["index.html"]
                ?: filesByPath.entries.firstOrNull { it.key.endsWith(".html", ignoreCase = true) }?.value
                ?: return """
                    <html><body style="background:#07090d;color:#ebf2fa;font-family:monospace;padding:20px;">
                    <h3 style="color:#10e89a">Live Web Preview Ready</h3>
                    <p>Command the Primary Operator in Chat to build a web app and it will render here instantly.</p>
                    </body></html>
                """.trimIndent()
            var html = entry
            val linkRegex = Regex("""<link[^>]+href=["']([^"']+\.css)["'][^>]*/?>""", RegexOption.IGNORE_CASE)
            html = linkRegex.replace(html) { m ->
                val ref = m.groupValues[1].removePrefix("./")
                filesByPath[ref]?.let { "<style>\n$it\n</style>" } ?: m.value
            }
            val scriptRegex = Regex("""<script[^>]+src=["']([^"']+\.js)["'][^>]*>\s*</script>""", RegexOption.IGNORE_CASE)
            html = scriptRegex.replace(html) { m ->
                val ref = m.groupValues[1].removePrefix("./")
                filesByPath[ref]?.let { "<script>\n$it\n</script>" } ?: m.value
            }
            return html
        }
    }
}
