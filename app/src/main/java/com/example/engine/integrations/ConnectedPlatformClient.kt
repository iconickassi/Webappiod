package com.example.engine.integrations

import com.example.data.local.ConnectedPlatformEntity
import com.example.data.local.GitHubAccountEntity
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.security.SovereignCryptoVault
import com.example.engine.security.ZeroTrustGuard
import com.example.engine.telemetry.AgentNetworkEgressMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class PlatformDispatchResult {
    data class Success(val status: String, val message: String) : PlatformDispatchResult()
    data class BlockedByZeroTrust(val reason: String) : PlatformDispatchResult()
    data class Error(val message: String) : PlatformDispatchResult()
}

/**
 * Sovereign multi-platform DevOps connector client for GitHub Actions, Vercel, Netlify,
 * Cloudflare Pages, GitLab CI, and custom HTTPS deployment hooks.
 * Enforces strict Air-Gap checks, HTTPS-only transport, and internal-network SSRF blocking.
 */
class ConnectedPlatformClient(
    private val repository: SovereignIdeRepository,
    private val githubClient: GitHubIntegrationClient
) {
    private val client = OkHttpClient.Builder()
        .addInterceptor(AgentNetworkEgressMonitor.createOkHttpInterceptor("Forge GitHub DevOps"))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun validateExternalHttpsEndpoint(rawUrl: String): Pair<Boolean, String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return false to "Endpoint URL is not configured yet."
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return false to "Malformed HTTPS URL."
        if (uri.scheme?.lowercase(Locale.US) != "https") {
            return false to "Connected platforms require strict HTTPS endpoints."
        }
        val host = uri.host?.lowercase(Locale.US)?.trim().orEmpty()
        if (host.isBlank()) return false to "Endpoint URL is missing a valid hostname."
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "0.0.0.0" ||
            host.startsWith("169.254.") || host == "metadata.google.internal" ||
            host.endsWith(".local") || ZeroTrustGuard.isRfc1918PrivateIpv4(host)
        ) {
            return false to "Blocked internal/private/metadata host ($host) by Zero-Trust SSRF policy."
        }
        return true to host
    }

    suspend fun probePlatform(
        platform: ConnectedPlatformEntity,
        settings: SovereignSettings,
        githubAccount: GitHubAccountEntity? = null
    ): PlatformDispatchResult = withContext(Dispatchers.IO) {
        if (settings.airGapEnforced) {
            val reason = "Master Air-Gap is ON. Disable Air-Gap in Zero-Trust Vault to probe ${platform.name}."
            repository.updateConnectedPlatformStatus(platform.id, "BLOCKED", reason)
            repository.logAudit("EGRESS_BLOCK", "PLATFORM_PROBE", platform.name, "DENY", reason)
            AgentNetworkEgressMonitor.recordBlockedAttempt("Forge GitHub DevOps", platform.endpointUrl.ifBlank { platform.name }, reason, method = "HEAD")
            return@withContext PlatformDispatchResult.BlockedByZeroTrust(reason)
        }

        if (platform.platformType == "GITHUB_ACTIONS") {
            return@withContext when (val auth = githubClient.verifyAccount(settings, githubAccount)) {
                is GitHubResult.Success -> {
                    repository.updateConnectedPlatformStatus(platform.id, "HEALTHY", auth.message)
                    PlatformDispatchResult.Success("HEALTHY", auth.message)
                }
                is GitHubResult.BlockedByZeroTrust -> {
                    repository.updateConnectedPlatformStatus(platform.id, "BLOCKED", auth.reason)
                    PlatformDispatchResult.BlockedByZeroTrust(auth.reason)
                }
                is GitHubResult.Error -> {
                    repository.updateConnectedPlatformStatus(platform.id, "ERROR", auth.message)
                    PlatformDispatchResult.Error(auth.message)
                }
            }
        }

        val effectiveUrl = when {
            platform.endpointUrl.isNotBlank() -> platform.endpointUrl.trim()
            platform.platformType == "VERCEL" && platform.apiToken.isNotBlank() -> "https://api.vercel.com/v9/projects?limit=5"
            platform.platformType == "NETLIFY" && platform.apiToken.isNotBlank() -> "https://api.netlify.com/api/v1/sites?per_page=5"
            platform.platformType == "GITLAB" && platform.apiToken.isNotBlank() -> "https://gitlab.com/api/v4/projects?membership=true&per_page=5"
            else -> ""
        }

        val (valid, hostOrErr) = validateExternalHttpsEndpoint(effectiveUrl)
        if (!valid) {
            repository.updateConnectedPlatformStatus(platform.id, "BLOCKED", hostOrErr)
            repository.logAudit("EGRESS_BLOCK", "PLATFORM_PROBE", platform.name, "DENY", hostOrErr)
            AgentNetworkEgressMonitor.recordBlockedAttempt("Forge GitHub DevOps", effectiveUrl.ifBlank { platform.name }, hostOrErr, method = "HEAD")
            return@withContext PlatformDispatchResult.BlockedByZeroTrust(hostOrErr)
        }

        repository.logAudit("EGRESS_ALLOW", "PLATFORM_PROBE", hostOrErr, "ALLOW", "Probing ${platform.platformType} connector")

        val plainPlatformToken = if (platform.apiToken.isNotBlank()) {
            SovereignCryptoVault.decryptToken(platform.apiToken)
        } else ""

        try {
            val isApiProbe = plainPlatformToken.isNotBlank() && (
                effectiveUrl.contains("api.vercel.com") ||
                    effectiveUrl.contains("api.netlify.com") ||
                    effectiveUrl.contains("/api/v4/")
                )
            val reqBuilder = Request.Builder()
                .url(effectiveUrl)
                .header("User-Agent", "Aegis-Sovereign-Ops/3.0")
            if (plainPlatformToken.isNotBlank()) {
                val authHeader = if (platform.platformType == "GITLAB") "PRIVATE-TOKEN" else "Authorization"
                val authVal = if (platform.platformType == "GITLAB") plainPlatformToken else "Bearer $plainPlatformToken"
                reqBuilder.header(authHeader, authVal)
            }
            val req = if (isApiProbe) reqBuilder.get().build() else reqBuilder.head().build()
            client.newCall(req).execute().use { res ->
                // Many deploy hooks reject HEAD with 405 Method Not Allowed while proving TLS reachability
                if (res.isSuccessful || (!isApiProbe && (res.code == 405 || res.code == 400))) {
                    val msg = "TLS verified on $hostOrErr (HTTP ${res.code})"
                    repository.updateConnectedPlatformStatus(platform.id, "HEALTHY", msg)
                    PlatformDispatchResult.Success("HEALTHY", msg)
                } else {
                    val msg = "${platform.name} returned HTTP ${res.code}"
                    repository.updateConnectedPlatformStatus(platform.id, "ERROR", msg)
                    PlatformDispatchResult.Error(msg)
                }
            }
        } catch (e: Exception) {
            val msg = "Probe failed for ${platform.name}: ${e.message}"
            repository.updateConnectedPlatformStatus(platform.id, "ERROR", msg)
            PlatformDispatchResult.Error(msg)
        }
    }

    suspend fun dispatchPlatformDeploy(
        platform: ConnectedPlatformEntity,
        settings: SovereignSettings,
        projectName: String,
        repoSlug: String,
        branch: String,
        commitHash: String,
        actor: String,
        githubAccount: GitHubAccountEntity? = null
    ): PlatformDispatchResult = withContext(Dispatchers.IO) {
        if (settings.airGapEnforced) {
            val reason = "Blocked ${platform.name} dispatch because Master Air-Gap is ON."
            repository.updateConnectedPlatformStatus(platform.id, "BLOCKED", reason)
            repository.logAudit("EGRESS_BLOCK", actor, platform.name, "DENY", reason)
            AgentNetworkEgressMonitor.recordBlockedAttempt(actor.ifBlank { "Forge GitHub DevOps" }, platform.endpointUrl.ifBlank { platform.name }, reason, method = "POST")
            return@withContext PlatformDispatchResult.BlockedByZeroTrust(reason)
        }
        if (!platform.enabled) {
            val reason = "${platform.name} connector is disabled."
            return@withContext PlatformDispatchResult.BlockedByZeroTrust(reason)
        }

        if (platform.platformType == "GITHUB_ACTIONS") {
            val targetRepo = repoSlug.ifBlank { platform.targetIdentifier }
            val workflow = platform.targetIdentifier.ifBlank { "aegis-ci.yml" }
            return@withContext when (val res = githubClient.triggerWorkflowDispatch(settings, targetRepo, workflow, branch, account = githubAccount)) {
                is GitHubResult.Success -> {
                    repository.updateConnectedPlatformStatus(platform.id, "DISPATCHED", res.message)
                    PlatformDispatchResult.Success("DISPATCHED", res.message)
                }
                is GitHubResult.BlockedByZeroTrust -> {
                    repository.updateConnectedPlatformStatus(platform.id, "BLOCKED", res.reason)
                    PlatformDispatchResult.BlockedByZeroTrust(res.reason)
                }
                is GitHubResult.Error -> {
                    repository.updateConnectedPlatformStatus(platform.id, "ERROR", res.message)
                    PlatformDispatchResult.Error(res.message)
                }
            }
        }

        val (valid, hostOrErr) = validateExternalHttpsEndpoint(platform.endpointUrl)
        if (!valid) {
            repository.updateConnectedPlatformStatus(platform.id, "BLOCKED", hostOrErr)
            repository.logAudit("EGRESS_BLOCK", actor, platform.name, "DENY", hostOrErr)
            AgentNetworkEgressMonitor.recordBlockedAttempt(actor.ifBlank { "Forge GitHub DevOps" }, platform.endpointUrl.ifBlank { platform.name }, hostOrErr, method = "POST")
            return@withContext PlatformDispatchResult.BlockedByZeroTrust(hostOrErr)
        }

        repository.logAudit(
            category = "PLATFORM_DISPATCH",
            actor = actor,
            target = "${platform.platformType}:$hostOrErr",
            verdict = "ALLOW",
            details = "Dispatched deploy for $projectName ($branch @ $commitHash)"
        )

        try {
            val payload = JSONObject()
                .put("source", "Aegis-Autonomous-Ops")
                .put("platform", platform.platformType)
                .put("environment", platform.environmentLabel)
                .put("project", projectName)
                .put("repo", repoSlug)
                .put("branch", branch)
                .put("snapshot", commitHash)
                .put("target", platform.targetIdentifier)
                .put("timestamp", System.currentTimeMillis())
                .toString()
                .toRequestBody(jsonMedia)

            val reqBuilder = Request.Builder()
                .url(platform.endpointUrl.trim())
                .header(AgentNetworkEgressMonitor.INTERNAL_AGENT_HEADER, actor.ifBlank { "Forge GitHub DevOps" })
                .header("User-Agent", "Aegis-Sovereign-Ops/3.0")
                .post(payload)
            val plainPlatformToken = if (platform.apiToken.isNotBlank()) {
                SovereignCryptoVault.decryptToken(platform.apiToken)
            } else ""
            if (plainPlatformToken.isNotBlank()) {
                val authHeader = if (platform.platformType == "GITLAB") "PRIVATE-TOKEN" else "Authorization"
                val authVal = if (platform.platformType == "GITLAB") plainPlatformToken else "Bearer $plainPlatformToken"
                reqBuilder.header(authHeader, authVal)
            }

            client.newCall(reqBuilder.build()).execute().use { res ->
                if (res.isSuccessful) {
                    val msg = "Dispatched to ${platform.name} (${platform.environmentLabel}, HTTP ${res.code})"
                    repository.updateConnectedPlatformStatus(platform.id, "DISPATCHED", msg)
                    PlatformDispatchResult.Success("DISPATCHED", msg)
                } else {
                    val msg = "${platform.name} rejected dispatch (HTTP ${res.code})"
                    repository.updateConnectedPlatformStatus(platform.id, "ERROR", msg)
                    PlatformDispatchResult.Error(msg)
                }
            }
        } catch (e: Exception) {
            val msg = "Dispatch error on ${platform.name}: ${e.message}"
            repository.updateConnectedPlatformStatus(platform.id, "ERROR", msg)
            PlatformDispatchResult.Error(msg)
        }
    }
}
