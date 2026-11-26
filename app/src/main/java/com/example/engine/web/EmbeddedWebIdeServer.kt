package com.example.engine.web

import android.os.Build
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.ai.AutonomousAgentEngine
import com.example.engine.ide.SovereignTerminalEngine
import com.example.engine.security.ZeroTrustGuard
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
)

/**
 * Production-grade embedded HTTP/1.1 Zero-Trust Web IDE Server running locally on Android.
 * - Constant-time 256-bit Bearer token verification on every /api endpoint.
 * - No wildcard CORS headers.
 * - Per-IP sliding-window rate limiter.
 * - Strict path sanitization and payload caps.
 */
class EmbeddedWebIdeServer(
    private val repository: SovereignIdeRepository,
    private val agentEngine: AutonomousAgentEngine,
    private val terminalEngine: SovereignTerminalEngine,
    private val settingsProvider: () -> SovereignSettings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val rateWindow = ConcurrentHashMap<String, MutableList<Long>>()
    private val maxRequestsPerMinute = 180
    private val maxBodyBytes = 2 * 1024 * 1024 // 2 MB cap

    private val _state = MutableStateFlow(
        WebServerState(
            lanUrl = ZeroTrustGuard.detectLocalLanIpv4()?.let { "http://$it:8443" }
        )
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
                    details = "Embedded Zero-Trust Web IDE server started"
                )
            }

            acceptJob = scope.launch {
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleClient(client) }
                }
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(isRunning = false, lastError = "Port $safePort unavailable: ${e.message}")
            }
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
            repository.logAudit(
                category = "TOKEN_ROTATE",
                actor = "IDE_USER",
                target = "web_session_token",
                verdict = "ALLOW",
                details = "Rotated 256-bit cryptographic Web IDE bearer token"
            )
        }
        return next
    }

    fun emergencyKillSwitch() {
        rotateToken()
        stop(reason = "EMERGENCY KILL SWITCH ACTIVATED — socket closed & token invalidated")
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

            // Serve static air-gapped Web IDE HTML at root
            if (request.method == "GET" && (request.path == "/" || request.path == "/index.html")) {
                sendResponse(output, 200, "text/html; charset=utf-8", WebIdeHtmlBundle.renderHtml())
                recordRequest(request.method, request.path, remoteIp, 200, blocked = false)
                return
            }

            // All /api/* endpoints strictly require valid constant-time Bearer token
            if (request.path.startsWith("/api/")) {
                val authHeader = request.headers["authorization"].orEmpty()
                val providedToken = if (authHeader.startsWith("Bearer ", ignoreCase = true)) {
                    authHeader.substring(7).trim()
                } else null

                if (!ZeroTrustGuard.verifyTokenConstantTime(providedToken, _state.value.sessionToken)) {
                    repository.logAudit(
                        category = "AUTH_FAIL",
                        actor = remoteIp,
                        target = request.path,
                        verdict = "DENY",
                        details = "Rejected unauthorized Web IDE API call (invalid or missing Bearer token)"
                    )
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
                    val obj = JSONObject().apply {
                        put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                        put("mode", if (settings.airGapEnforced) "AIR-GAPPED" else "LOCAL ALLOWLIST")
                        put("provider", settings.llmProvider.displayName)
                        put("port", _state.value.port)
                    }
                    200 to obj.toString()
                }

                req.method == "GET" && req.path == "/api/projects" -> {
                    val projects = repository.getProjectsOnce()
                    val arr = JSONArray()
                    projects.forEach { p ->
                        arr.put(
                            JSONObject()
                                .put("id", p.id)
                                .put("name", p.name)
                                .put("template", p.templateType)
                        )
                    }
                    200 to JSONObject().put("projects", arr).toString()
                }

                req.method == "GET" && req.path == "/api/files" -> {
                    val projectId = req.query["projectId"]?.toLongOrNull()
                        ?: return 400 to """{"error":"Missing projectId"}"""
                    val files = repository.getFilesOnce(projectId)
                    val arr = JSONArray()
                    files.forEach { f ->
                        arr.put(
                            JSONObject()
                                .put("path", f.relativePath)
                                .put("language", f.language)
                                .put("sha256", f.sha256)
                        )
                    }
                    200 to JSONObject().put("files", arr).toString()
                }

                req.method == "GET" && req.path == "/api/file" -> {
                    val projectId = req.query["projectId"]?.toLongOrNull()
                        ?: return 400 to """{"error":"Missing projectId"}"""
                    val path = req.query["path"] ?: return 400 to """{"error":"Missing path"}"""
                    val file = repository.getFileByPath(projectId, path)
                        ?: return 404 to """{"error":"File not found"}"""
                    val obj = JSONObject()
                        .put("path", file.relativePath)
                        .put("language", file.language)
                        .put("content", file.content)
                        .put("sha256", file.sha256)
                    200 to obj.toString()
                }

                (req.method == "PUT" || req.method == "POST") && req.path == "/api/file" -> {
                    val body = JSONObject(req.body)
                    val projectId = body.optLong("projectId", -1L)
                    val path = body.optString("path", "")
                    val content = body.optString("content", "")
                    if (projectId <= 0 || ZeroTrustGuard.sanitizeRelativePath(path) == null) {
                        return 400 to """{"error":"Invalid projectId or unsafe file path"}"""
                    }
                    val saved = repository.saveFile(projectId, path, content, actor = "WEB_IDE")
                    200 to JSONObject().put("path", saved.relativePath).put("sha256", saved.sha256).toString()
                }

                req.method == "POST" && req.path == "/api/command" -> {
                    val body = JSONObject(req.body)
                    val projectId = body.optLong("projectId", -1L)
                    val command = body.optString("command", "")
                    if (projectId <= 0) return 400 to """{"error":"Invalid projectId"}"""
                    val url = _state.value.lanUrl ?: _state.value.loopbackUrl
                    val result = terminalEngine.execute(command, projectId, settings, url)
                    200 to JSONObject()
                        .put("output", result.output)
                        .put("isError", result.isError)
                        .toString()
                }

                req.method == "POST" && req.path == "/api/agent" -> {
                    val body = JSONObject(req.body)
                    val projectId = body.optLong("projectId", -1L)
                    val prompt = body.optString("prompt", "")
                    val activePath = body.optString("activePath").ifBlank { null }
                    if (projectId <= 0 || prompt.isBlank()) {
                        return 400 to """{"error":"projectId and prompt required"}"""
                    }
                    val run = agentEngine.executeTask(projectId, prompt, activePath, settings)
                    val patchesArr = JSONArray()
                    run.patches.forEach { p ->
                        patchesArr.put(
                            JSONObject()
                                .put("path", p.relativePath)
                                .put("action", p.action)
                                .put("rationale", p.rationale)
                        )
                    }
                    200 to JSONObject()
                        .put("provider", run.entity.providerLabel)
                        .put("summary", run.entity.summary)
                        .put("status", run.entity.status)
                        .put("patches", patchesArr)
                        .toString()
                }

                req.method == "GET" && req.path == "/api/preview" -> {
                    val projectId = req.query["projectId"]?.toLongOrNull()
                        ?: return 400 to """{"error":"Missing projectId"}"""
                    val files = repository.getFilesOnce(projectId)
                    val bundled = bundleHtmlPreview(files.associate { it.relativePath to it.content })
                    200 to JSONObject().put("html", bundled).toString()
                }

                else -> 404 to """{"error":"Unknown API route"}"""
            }
        } catch (e: SecurityException) {
            403 to JSONObject().put("error", e.message ?: "Forbidden").toString()
        } catch (e: Exception) {
            500 to JSONObject().put("error", e.message ?: "Internal server error").toString()
        }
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

    private fun sendResponse(
        out: java.io.OutputStream,
        status: Int,
        contentType: String,
        body: String
    ) {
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
        val headerStr = headerBuf.toString(Charsets.UTF_8.name())
        val lines = headerStr.split("\r\n").filter { it.isNotEmpty() }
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
                    val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                    val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                    queryMap[k] = v
                }
            }
        }
        val headers = mutableMapOf<String, String>()
        lines.drop(1).forEach { line ->
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
        }
        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, maxBodyBytes) ?: 0
        val bodyBytes = ByteArray(contentLength)
        var readSoFar = 0
        while (readSoFar < contentLength) {
            val n = input.read(bodyBytes, readSoFar, contentLength - readSoFar)
            if (n <= 0) break
            readSoFar += n
        }
        return ParsedHttpRequest(
            method = method,
            path = pathPart,
            query = queryMap,
            headers = headers,
            body = String(bodyBytes, 0, readSoFar, Charsets.UTF_8)
        )
    }

    companion object {
        /**
         * Bundles HTML with sibling local CSS and JS files inline for air-gapped iframe/WebView preview.
         */
        fun bundleHtmlPreview(filesByPath: Map<String, String>): String {
            val entry = filesByPath["index.html"]
                ?: filesByPath.entries.firstOrNull { it.key.endsWith(".html", ignoreCase = true) }?.value
                ?: return """
                    <html><body style="background:#07090d;color:#ebf2fa;font-family:monospace;padding:20px;">
                    <h3 style="color:#10e89a">No HTML entry file in this workspace</h3>
                    <p>Create an index.html file or run the Sovereign Agent to generate an interactive web module.</p>
                    </body></html>
                """.trimIndent()

            var html = entry
            // Inline local <link rel="stylesheet" href="...">
            val linkRegex = Regex("""<link[^>]+href=["']([^"']+\.css)["'][^>]*/?>""", RegexOption.IGNORE_CASE)
            html = linkRegex.replace(html) { match ->
                val ref = match.groupValues[1].removePrefix("./")
                val css = filesByPath[ref]
                if (css != null) "<style>\n$css\n</style>" else match.value
            }
            // Inline local <script src="..."></script>
            val scriptRegex = Regex("""<script[^>]+src=["']([^"']+\.js)["'][^>]*>\s*</script>""", RegexOption.IGNORE_CASE)
            html = scriptRegex.replace(html) { match ->
                val ref = match.groupValues[1].removePrefix("./")
                val js = filesByPath[ref]
                if (js != null) "<script>\n$js\n</script>" else match.value
            }
            return html
        }
    }
}
