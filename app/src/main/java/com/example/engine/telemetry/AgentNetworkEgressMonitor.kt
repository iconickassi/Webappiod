package com.example.engine.telemetry

import android.net.TrafficStats
import android.os.Process
import com.example.data.local.WorkforceAgentEntity
import com.example.engine.security.ZeroTrustGuard
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class EgressDestinationScope(val label: String, val isExternal: Boolean) {
    LOOPBACK("Loopback", false),
    LAN("Private LAN", false),
    EXTERNAL_TLS("External HTTPS", true),
    EXTERNAL_CLEARTEXT("Cleartext HTTP", true)
}

enum class EgressAlertSeverity(val label: String) {
    CLEAN("ZERO-TRUST CLEAN"),
    MONITORED("AUTHORIZED EGRESS"),
    WARNING("ELEVATED EGRESS"),
    UNEXPECTED("UNEXPECTED EGRESS")
}

data class AgentEgressEvent(
    val id: Long,
    val timestampMs: Long,
    val agentId: String,
    val agentName: String,
    val method: String,
    val host: String,
    val endpointPreview: String,
    val scope: EgressDestinationScope,
    val outgoingBytes: Long,
    val incomingBytes: Long,
    val statusCode: Int,
    val blocked: Boolean,
    val unexpected: Boolean,
    val reason: String
)

data class AgentEgressProfile(
    val agentId: String,
    val agentName: String,
    val role: String,
    val outgoingBytes: Long = 0L,
    val externalOutgoingBytes: Long = 0L,
    val incomingBytes: Long = 0L,
    val requestCount: Int = 0,
    val blockedCount: Int = 0,
    val unexpectedCount: Int = 0,
    val lastHost: String = "",
    val lastActivityMs: Long = 0L,
    val status: EgressAlertSeverity = EgressAlertSeverity.CLEAN,
    val allowExternalEgress: Boolean = false
)

data class EgressTimelinePoint(
    val timestampMs: Long,
    val authorizedBytes: Long,
    val unexpectedBytes: Long
)

data class NetworkEgressSnapshot(
    val totalOutgoingBytes: Long = 0L,
    val totalExternalOutgoingBytes: Long = 0L,
    val totalIncomingBytes: Long = 0L,
    val totalRequests: Int = 0,
    val totalBlockedAttempts: Int = 0,
    val unexpectedEgressEvents: Int = 0,
    val osUidTxBytesSupported: Boolean = false,
    val osUidTxBytesSession: Long = 0L,
    val unaccountedOsTxBytes: Long = 0L,
    val airGapEnforced: Boolean = true,
    val overallSeverity: EgressAlertSeverity = EgressAlertSeverity.CLEAN,
    val agents: List<AgentEgressProfile> = emptyList(),
    val recentEvents: List<AgentEgressEvent> = emptyList(),
    val timeline: List<EgressTimelinePoint> = emptyList(),
    val alertThresholdBytes: Long = DEFAULT_ALERT_THRESHOLD_BYTES,
    val lastUpdatedMs: Long = System.currentTimeMillis()
) {
    companion object {
        const val DEFAULT_ALERT_THRESHOLD_BYTES: Long = 256L * 1024L // 256 KB
    }
}

/**
 * Zero-Trust per-agent network egress monitor.
 * Instruments every outbound OkHttp client via [createOkHttpInterceptor], tracks exact outgoing
 * request + header + body bytes per autonomous agent, logs Zero-Trust blocked egress attempts,
 * and cross-checks against Android kernel [TrafficStats.getUidTxBytes] to detect unexpected or
 * unattributed egress.
 */
object AgentNetworkEgressMonitor {

    const val INTERNAL_AGENT_HEADER = "X-Aegis-Agent"
    private const val MAX_RECENT_EVENTS = 60
    private const val MAX_TIMELINE_POINTS = 24
    private const val TLS_OVERHEAD_ALLOWANCE_BYTES = 16L * 1024L
    private const val UNACCOUNTED_AIRGAP_TOLERANCE_BYTES = 4L * 1024L
    private const val UNACCOUNTED_OPEN_TOLERANCE_BYTES = 64L * 1024L

    private val lock = Any()
    private val eventCounter = AtomicLong(1L)

    @Volatile
    private var airGapEnforced: Boolean = true

    @Volatile
    private var alertThresholdBytes: Long = NetworkEgressSnapshot.DEFAULT_ALERT_THRESHOLD_BYTES

    private var osTxBaselineBytes: Long = readRawUidTxBytes()
    private var lastObservedOsTxSession: Long = 0L
    private var osTxSupported: Boolean = osTxBaselineBytes >= 0L
    private var lastUnaccountedAlertBytes: Long = 0L

    private val agentProfiles = LinkedHashMap<String, AgentEgressProfile>()
    private val recentEvents = ArrayDeque<AgentEgressEvent>(MAX_RECENT_EVENTS + 1)
    private val timeline = ArrayDeque<EgressTimelinePoint>(MAX_TIMELINE_POINTS + 1)

    private val _snapshot = MutableStateFlow(NetworkEgressSnapshot())
    val snapshot: StateFlow<NetworkEgressSnapshot> = _snapshot.asStateFlow()

    private val _unexpectedAlerts = MutableSharedFlow<AgentEgressEvent>(extraBufferCapacity = 16)
    val unexpectedAlerts: SharedFlow<AgentEgressEvent> = _unexpectedAlerts.asSharedFlow()

    init {
        synchronized(lock) {
            seedBaselineAgentsLocked()
            rebuildSnapshotLocked()
        }
    }

    private fun seedBaselineAgentsLocked() {
        ensureAgentLocked("oma_operations_manager", "OMa Operations Manager", "Autonomous Orchestrator", allowExternal = false)
        ensureAgentLocked("primary_operator", "Primary Operator", "Code & Local LLM Agent", allowExternal = false)
        ensureAgentLocked("forge_github_devops", "Forge GitHub DevOps", "Git & CI/CD Agent", allowExternal = true)
        ensureAgentLocked("sentinel_security", "Sentinel Security Auditor", "Zero-Trust Policy Agent", allowExternal = false)
        ensureAgentLocked("backup_trace_relay", "Backup & Trace Relay", "Audit Archive Agent", allowExternal = true)
    }

    private fun ensureAgentLocked(
        id: String,
        name: String,
        role: String,
        allowExternal: Boolean
    ): AgentEgressProfile {
        val existing = agentProfiles[id]
        if (existing != null) return existing
        val created = AgentEgressProfile(
            agentId = id,
            agentName = name,
            role = role,
            allowExternalEgress = allowExternal
        )
        agentProfiles[id] = created
        return created
    }

    fun normalizeAgentId(agentName: String): String {
        val clean = agentName.trim().lowercase(Locale.US)
        return when {
            clean.contains("oma") -> "oma_operations_manager"
            clean.contains("operator") || clean.contains("llm") -> "primary_operator"
            clean.contains("forge") || clean.contains("git") || clean.contains("devops") || clean.contains("platform") || clean.contains("ops") -> "forge_github_devops"
            clean.contains("sentinel") || clean.contains("security") || clean.contains("audit") -> "sentinel_security"
            clean.contains("backup") || clean.contains("relay") || clean.contains("trace") -> "backup_trace_relay"
            else -> clean.replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "autonomous_agent" }
        }
    }

    fun syncWorkforceAgents(workforce: List<WorkforceAgentEntity>) {
        synchronized(lock) {
            seedBaselineAgentsLocked()
            workforce.forEach { agent ->
                val id = normalizeAgentId(agent.name)
                val existing = agentProfiles[id]
                val externalCapable = agent.role.contains("DEVOPS", ignoreCase = true) ||
                    agent.role.contains("DEPLOY", ignoreCase = true) ||
                    agent.name.contains("Forge", ignoreCase = true)
                if (existing == null) {
                    agentProfiles[id] = AgentEgressProfile(
                        agentId = id,
                        agentName = agent.name.ifBlank { "Autonomous Agent" },
                        role = agent.role.ifBlank { "Specialist Agent" },
                        allowExternalEgress = externalCapable
                    )
                }
            }
            rebuildSnapshotLocked()
        }
    }

    fun updateAirGapState(enforced: Boolean) {
        airGapEnforced = enforced
        synchronized(lock) {
            rebuildSnapshotLocked()
        }
    }

    fun setAlertThresholdBytes(thresholdBytes: Long) {
        alertThresholdBytes = thresholdBytes.coerceIn(16L * 1024L, 50L * 1024L * 1024L)
        synchronized(lock) {
            agentProfiles.keys.toList().forEach { id ->
                val p = agentProfiles[id] ?: return@forEach
                agentProfiles[id] = p.copy(status = computeAgentSeverity(p))
            }
            rebuildSnapshotLocked()
        }
    }

    fun resetCounters() {
        synchronized(lock) {
            osTxBaselineBytes = readRawUidTxBytes()
            osTxSupported = osTxBaselineBytes >= 0L
            lastObservedOsTxSession = 0L
            lastUnaccountedAlertBytes = 0L
            recentEvents.clear()
            timeline.clear()
            val resetMap = LinkedHashMap<String, AgentEgressProfile>()
            agentProfiles.values.forEach { p ->
                resetMap[p.agentId] = p.copy(
                    outgoingBytes = 0L,
                    externalOutgoingBytes = 0L,
                    incomingBytes = 0L,
                    requestCount = 0,
                    blockedCount = 0,
                    unexpectedCount = 0,
                    lastHost = "",
                    lastActivityMs = 0L,
                    status = EgressAlertSeverity.CLEAN
                )
            }
            agentProfiles.clear()
            agentProfiles.putAll(resetMap)
            rebuildSnapshotLocked()
        }
    }

    /**
     * Polls Android kernel UID TX byte counter via [TrafficStats.getUidTxBytes] to detect
     * any unexpected or unattributed outgoing traffic (e.g. WebView or background socket leak).
     */
    fun pollOsTrafficStats(overrideUidTxBytes: Long? = null): NetworkEgressSnapshot {
        val currentRaw = overrideUidTxBytes ?: readRawUidTxBytes()
        var unexpectedLeakEvent: AgentEgressEvent? = null
        synchronized(lock) {
            if (currentRaw >= 0L) {
                osTxSupported = true
                if (osTxBaselineBytes < 0L || currentRaw < osTxBaselineBytes) {
                    osTxBaselineBytes = currentRaw
                }
                lastObservedOsTxSession = (currentRaw - osTxBaselineBytes).coerceAtLeast(0L)
            } else {
                osTxSupported = false
            }

            val accountedTotal = agentProfiles.values.sumOf { it.outgoingBytes }
            val unaccounted = computeUnaccountedOsBytesLocked(accountedTotal)
            val driftThreshold = if (airGapEnforced) UNACCOUNTED_AIRGAP_TOLERANCE_BYTES else UNACCOUNTED_OPEN_TOLERANCE_BYTES
            if (unaccounted > driftThreshold && unaccounted - lastUnaccountedAlertBytes >= driftThreshold) {
                lastUnaccountedAlertBytes = unaccounted
                val deltaBytes = unaccounted
                val evt = AgentEgressEvent(
                    id = eventCounter.getAndIncrement(),
                    timestampMs = System.currentTimeMillis(),
                    agentId = "unattributed_os_egress",
                    agentName = "Unattributed OS Egress",
                    method = "SOCKET",
                    host = "kernel:uid-${Process.myUid()}",
                    endpointPreview = "TrafficStats UID TX drift",
                    scope = EgressDestinationScope.EXTERNAL_TLS,
                    outgoingBytes = deltaBytes,
                    incomingBytes = 0L,
                    statusCode = 0,
                    blocked = false,
                    unexpected = true,
                    reason = "OS TrafficStats reported ${formatBytes(deltaBytes)} of outgoing bytes not attributed to authorized agents"
                )
                pushEventLocked(evt)
                appendTimelineLocked(authorizedBytes = 0L, unexpectedBytes = deltaBytes)
                unexpectedLeakEvent = evt
            }
            rebuildSnapshotLocked()
        }
        unexpectedLeakEvent?.let { _unexpectedAlerts.tryEmit(it) }
        return _snapshot.value
    }

    /**
     * Creates an OkHttp [Interceptor] that attributes every request to the originating autonomous
     * agent, strips internal attribution headers before transmitting, enforces Air-Gap defense-in-depth,
     * and records exact outgoing + incoming bytes.
     */
    fun createOkHttpInterceptor(defaultAgentName: String): Interceptor = Interceptor { chain ->
        val original = chain.request()
        val attributedAgent = original.header(INTERNAL_AGENT_HEADER)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: defaultAgentName

        // Strip internal header so zero attribution metadata leaves the device
        val cleanRequest = if (original.header(INTERNAL_AGENT_HEADER) != null) {
            original.newBuilder().removeHeader(INTERNAL_AGENT_HEADER).build()
        } else {
            original
        }

        val host = cleanRequest.url.host.lowercase(Locale.US)
        val scheme = cleanRequest.url.scheme.lowercase(Locale.US)
        val scope = classifyScope(host, scheme)
        val outgoingBytes = measureRequestBytes(cleanRequest)
        val endpointPreview = buildEndpointPreview(cleanRequest)

        // Defense-in-depth Air-Gap wire check
        if (airGapEnforced && scope != EgressDestinationScope.LOOPBACK) {
            val reason = "Interceptor hard-blocked unexpected ${scope.label} egress to $host while Master Air-Gap is ON"
            recordOutgoingTraffic(
                agentName = attributedAgent,
                method = cleanRequest.method,
                host = host,
                endpointPreview = endpointPreview,
                scope = scope,
                outgoingBytes = 0L,
                incomingBytes = 0L,
                statusCode = 403,
                blocked = true,
                unexpected = true,
                reason = reason
            )
            return@Interceptor Response.Builder()
                .request(cleanRequest)
                .protocol(Protocol.HTTP_1_1)
                .code(403)
                .message("Blocked by Zero-Trust Air-Gap Egress Monitor")
                .body("{\"error\":\"$reason\"}".toResponseBody("application/json".toMediaType()))
                .build()
        }

        var responseCode = 0
        var incomingBytes = 0L
        var errorDetail = ""
        val response = try {
            val res = chain.proceed(cleanRequest)
            responseCode = res.code
            incomingBytes = measureResponseBytes(res)
            res
        } catch (e: Exception) {
            errorDetail = e.message ?: "Network error"
            recordOutgoingTraffic(
                agentName = attributedAgent,
                method = cleanRequest.method,
                host = host,
                endpointPreview = endpointPreview,
                scope = scope,
                outgoingBytes = outgoingBytes,
                incomingBytes = 0L,
                statusCode = 0,
                blocked = false,
                unexpected = evaluateUnexpected(attributedAgent, scope, outgoingBytes),
                reason = "Attempted ${formatBytes(outgoingBytes)} TX ($errorDetail)"
            )
            throw e
        }

        val isUnexpected = evaluateUnexpected(attributedAgent, scope, outgoingBytes)
        val reason = when {
            isUnexpected && scope == EgressDestinationScope.EXTERNAL_CLEARTEXT ->
                "Unexpected cleartext external HTTP egress (${formatBytes(outgoingBytes)}) to $host"
            isUnexpected ->
                "Unexpected external egress (${formatBytes(outgoingBytes)}) by $attributedAgent to $host"
            else ->
                "Authorized ${scope.label} (${formatBytes(outgoingBytes)} TX · ${formatBytes(incomingBytes)} RX)"
        }

        recordOutgoingTraffic(
            agentName = attributedAgent,
            method = cleanRequest.method,
            host = host,
            endpointPreview = endpointPreview,
            scope = scope,
            outgoingBytes = outgoingBytes,
            incomingBytes = incomingBytes,
            statusCode = responseCode,
            blocked = false,
            unexpected = isUnexpected,
            reason = reason
        )

        response
    }

    /**
     * Records an outbound request attempt blocked before reaching the wire (e.g. by ZeroTrustGuard
     * or Air-Gap lock) so operators have full visibility into prevented egress per agent.
     */
    fun recordBlockedAttempt(
        agentName: String,
        targetUrlOrHost: String,
        reason: String,
        method: String = "BLOCKED"
    ) {
        val parsed = runCatching { URI(targetUrlOrHost) }.getOrNull()
        val host = parsed?.host?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
            ?: targetUrlOrHost.take(64)
        val scheme = parsed?.scheme?.lowercase(Locale.US).orEmpty().ifBlank { "https" }
        val scope = classifyScope(host, scheme)
        recordOutgoingTraffic(
            agentName = agentName,
            method = method,
            host = host,
            endpointPreview = targetUrlOrHost.take(96),
            scope = scope,
            outgoingBytes = 0L,
            incomingBytes = 0L,
            statusCode = 403,
            blocked = true,
            unexpected = false,
            reason = reason
        )
    }

    /**
     * Records a measured outgoing traffic event (used by [createOkHttpInterceptor] and unit tests).
     */
    fun recordOutgoingTraffic(
        agentName: String,
        method: String,
        host: String,
        endpointPreview: String,
        scope: EgressDestinationScope,
        outgoingBytes: Long,
        incomingBytes: Long,
        statusCode: Int,
        blocked: Boolean,
        unexpected: Boolean,
        reason: String
    ): AgentEgressEvent {
        val safeOut = outgoingBytes.coerceAtLeast(0L)
        val safeIn = incomingBytes.coerceAtLeast(0L)
        val agentId = normalizeAgentId(agentName)
        val now = System.currentTimeMillis()
        var triggerAlert = unexpected
        val event: AgentEgressEvent

        synchronized(lock) {
            val base = ensureAgentLocked(
                id = agentId,
                name = agentName.ifBlank { "Autonomous Agent" },
                role = inferRoleForAgent(agentId),
                allowExternal = agentId == "forge_github_devops" || agentId == "backup_trace_relay"
            )
            val newExternalOut = base.externalOutgoingBytes + if (scope.isExternal && !blocked) safeOut else 0L
            val crossedSpikeThreshold = !blocked && scope.isExternal &&
                base.externalOutgoingBytes < alertThresholdBytes &&
                newExternalOut >= alertThresholdBytes
            if (crossedSpikeThreshold) {
                triggerAlert = true
            }

            val updatedProfile = base.copy(
                outgoingBytes = base.outgoingBytes + if (!blocked) safeOut else 0L,
                externalOutgoingBytes = newExternalOut,
                incomingBytes = base.incomingBytes + if (!blocked) safeIn else 0L,
                requestCount = base.requestCount + if (!blocked) 1 else 0,
                blockedCount = base.blockedCount + if (blocked) 1 else 0,
                unexpectedCount = base.unexpectedCount + if (unexpected || crossedSpikeThreshold) 1 else 0,
                lastHost = host,
                lastActivityMs = now
            )
            agentProfiles[agentId] = updatedProfile.copy(status = computeAgentSeverity(updatedProfile))

            event = AgentEgressEvent(
                id = eventCounter.getAndIncrement(),
                timestampMs = now,
                agentId = agentId,
                agentName = updatedProfile.agentName,
                method = method,
                host = host,
                endpointPreview = endpointPreview,
                scope = scope,
                outgoingBytes = safeOut,
                incomingBytes = safeIn,
                statusCode = statusCode,
                blocked = blocked,
                unexpected = unexpected || crossedSpikeThreshold,
                reason = if (crossedSpikeThreshold && !unexpected) {
                    "Agent exceeded ${formatBytes(alertThresholdBytes)} external egress alert threshold ($reason)"
                } else {
                    reason
                }
            )
            pushEventLocked(event)
            if (!blocked && safeOut > 0L) {
                appendTimelineLocked(
                    authorizedBytes = if (event.unexpected) 0L else safeOut,
                    unexpectedBytes = if (event.unexpected) safeOut else 0L
                )
            }
            rebuildSnapshotLocked()
        }

        if (triggerAlert) {
            _unexpectedAlerts.tryEmit(event)
        }
        return event
    }

    private fun evaluateUnexpected(
        agentName: String,
        scope: EgressDestinationScope,
        outgoingBytes: Long
    ): Boolean {
        if (airGapEnforced && scope != EgressDestinationScope.LOOPBACK) return true
        if (scope == EgressDestinationScope.EXTERNAL_CLEARTEXT) return true
        val id = normalizeAgentId(agentName)
        val profile = synchronized(lock) { agentProfiles[id] }
        if (scope.isExternal && profile != null && !profile.allowExternalEgress) {
            return true
        }
        if (scope.isExternal && outgoingBytes >= alertThresholdBytes) {
            return true
        }
        return false
    }

    private fun computeAgentSeverity(profile: AgentEgressProfile): EgressAlertSeverity {
        return when {
            profile.unexpectedCount > 0 -> EgressAlertSeverity.UNEXPECTED
            profile.externalOutgoingBytes >= alertThresholdBytes -> EgressAlertSeverity.UNEXPECTED
            profile.externalOutgoingBytes >= (alertThresholdBytes / 2L) || profile.blockedCount > 0 -> EgressAlertSeverity.WARNING
            profile.outgoingBytes > 0L -> EgressAlertSeverity.MONITORED
            else -> EgressAlertSeverity.CLEAN
        }
    }

    private fun computeUnaccountedOsBytesLocked(accountedTotal: Long): Long {
        if (!osTxSupported) return 0L
        val allowed = accountedTotal + TLS_OVERHEAD_ALLOWANCE_BYTES
        return (lastObservedOsTxSession - allowed).coerceAtLeast(0L)
    }

    private fun pushEventLocked(event: AgentEgressEvent) {
        recentEvents.addFirst(event)
        while (recentEvents.size > MAX_RECENT_EVENTS) {
            recentEvents.removeLast()
        }
    }

    private fun appendTimelineLocked(authorizedBytes: Long, unexpectedBytes: Long) {
        timeline.addLast(
            EgressTimelinePoint(
                timestampMs = System.currentTimeMillis(),
                authorizedBytes = authorizedBytes,
                unexpectedBytes = unexpectedBytes
            )
        )
        while (timeline.size > MAX_TIMELINE_POINTS) {
            timeline.removeFirst()
        }
    }

    private fun rebuildSnapshotLocked() {
        val list = agentProfiles.values
            .sortedWith(
                compareByDescending<AgentEgressProfile> { it.unexpectedCount }
                    .thenByDescending { it.outgoingBytes }
                    .thenByDescending { it.blockedCount }
                    .thenBy { it.agentName }
            )
        val totalOut = list.sumOf { it.outgoingBytes }
        val totalExtOut = list.sumOf { it.externalOutgoingBytes }
        val totalIn = list.sumOf { it.incomingBytes }
        val totalReq = list.sumOf { it.requestCount }
        val totalBlocked = list.sumOf { it.blockedCount }
        val unexpectedCount = recentEvents.count { it.unexpected }
        val unaccounted = computeUnaccountedOsBytesLocked(totalOut)
        val driftThreshold = if (airGapEnforced) UNACCOUNTED_AIRGAP_TOLERANCE_BYTES else UNACCOUNTED_OPEN_TOLERANCE_BYTES

        val overall = when {
            unexpectedCount > 0 || unaccounted > driftThreshold || list.any { it.status == EgressAlertSeverity.UNEXPECTED } ->
                EgressAlertSeverity.UNEXPECTED
            totalExtOut >= (alertThresholdBytes / 2L) || totalBlocked > 0 || list.any { it.status == EgressAlertSeverity.WARNING } ->
                EgressAlertSeverity.WARNING
            totalOut > 0L -> EgressAlertSeverity.MONITORED
            else -> EgressAlertSeverity.CLEAN
        }

        _snapshot.value = NetworkEgressSnapshot(
            totalOutgoingBytes = totalOut,
            totalExternalOutgoingBytes = totalExtOut,
            totalIncomingBytes = totalIn,
            totalRequests = totalReq,
            totalBlockedAttempts = totalBlocked,
            unexpectedEgressEvents = unexpectedCount,
            osUidTxBytesSupported = osTxSupported,
            osUidTxBytesSession = lastObservedOsTxSession,
            unaccountedOsTxBytes = unaccounted,
            airGapEnforced = airGapEnforced,
            overallSeverity = overall,
            agents = list,
            recentEvents = recentEvents.toList(),
            timeline = timeline.toList(),
            alertThresholdBytes = alertThresholdBytes,
            lastUpdatedMs = System.currentTimeMillis()
        )
    }

    private fun measureRequestBytes(request: Request): Long {
        // Request line: "POST /path?q=1 HTTP/1.1\r\n"
        var bytes = (request.method.length + request.url.encodedPath.length + 14).toLong()
        request.url.encodedQuery?.let { bytes += it.length + 1 }
        // Headers
        for (i in 0 until request.headers.size) {
            bytes += request.headers.name(i).toByteArray(Charsets.UTF_8).size +
                request.headers.value(i).toByteArray(Charsets.UTF_8).size + 4L
        }
        bytes += 2L // trailing CRLF
        // Body
        val body = request.body
        if (body != null) {
            val contentLen = runCatching { body.contentLength() }.getOrDefault(-1L)
            bytes += if (contentLen >= 0L) {
                contentLen
            } else {
                runCatching {
                    val buf = Buffer()
                    body.writeTo(buf)
                    buf.size
                }.getOrDefault(0L)
            }
        }
        return bytes
    }

    private fun measureResponseBytes(response: Response): Long {
        val headerLen = response.header("Content-Length")?.toLongOrNull()
        if (headerLen != null && headerLen >= 0L) return headerLen
        val bodyLen = runCatching { response.body?.contentLength() ?: -1L }.getOrDefault(-1L)
        if (bodyLen >= 0L) return bodyLen
        return runCatching { response.peekBody(64L * 1024L).bytes().size.toLong() }.getOrDefault(0L)
    }

    private fun buildEndpointPreview(request: Request): String {
        val path = request.url.encodedPath.ifBlank { "/" }
        return "${request.url.host}$path".take(96)
    }

    private fun inferRoleForAgent(agentId: String): String = when (agentId) {
        "oma_operations_manager" -> "Autonomous Orchestrator"
        "primary_operator" -> "Code & Local LLM Agent"
        "forge_github_devops" -> "Git & CI/CD Agent"
        "sentinel_security" -> "Zero-Trust Policy Agent"
        "backup_trace_relay" -> "Audit Archive Agent"
        else -> "Autonomous Agent"
    }

    fun classifyScope(host: String, scheme: String): EgressDestinationScope {
        val h = host.lowercase(Locale.US).trim()
        if (h == "localhost" || h == "127.0.0.1" || h == "::1" || h == "10.0.2.2" || h.endsWith(".local")) {
            return EgressDestinationScope.LOOPBACK
        }
        if (ZeroTrustGuard.isRfc1918PrivateIpv4(h)) {
            return EgressDestinationScope.LAN
        }
        return if (scheme.equals("https", ignoreCase = true)) {
            EgressDestinationScope.EXTERNAL_TLS
        } else {
            EgressDestinationScope.EXTERNAL_CLEARTEXT
        }
    }

    private fun readRawUidTxBytes(): Long {
        return runCatching {
            val raw = TrafficStats.getUidTxBytes(Process.myUid())
            if (raw == TrafficStats.UNSUPPORTED.toLong() || raw < 0L) -1L else raw
        }.getOrDefault(-1L)
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }
}
