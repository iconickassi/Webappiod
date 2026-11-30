package com.example.engine.integrations

import android.util.Base64
import com.example.data.local.GitHubAccountEntity
import com.example.data.local.WorkspaceFileEntity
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
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

data class GitHubRepoSummary(
    val fullName: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val description: String,
    val language: String
)

data class GitHubBranchInfo(
    val name: String,
    val sha: String,
    val isProtected: Boolean
)

data class GitHubPullRequestInfo(
    val number: Int,
    val title: String,
    val state: String,
    val headRef: String,
    val baseRef: String,
    val htmlUrl: String,
    val author: String
)

data class GitHubWorkflowRunInfo(
    val id: Long,
    val name: String,
    val status: String, // queued, in_progress, completed
    val conclusion: String, // success, failure, cancelled, neutral, ""
    val branch: String,
    val event: String,
    val htmlUrl: String,
    val createdAt: String
)

data class GitHubIssueInfo(
    val number: Int,
    val title: String,
    val author: String,
    val labels: List<String>,
    val htmlUrl: String
)

sealed class GitHubResult<out T> {
    data class Success<T>(val data: T, val message: String = "") : GitHubResult<T>()
    data class BlockedByZeroTrust(val reason: String) : GitHubResult<Nothing>()
    data class Error(val message: String) : GitHubResult<Nothing>()
}

/**
 * Real GitHub REST API v3 & HTTPS Deploy Webhook client gated strictly by Zero-Trust policies.
 * Supports repositories, branches, pull requests, GitHub Actions CI/CD workflows, and issues.
 * Never hardcodes credentials; uses user-supplied PAT stored strictly in local DataStore.
 */
class GitHubIntegrationClient(
    private val repository: SovereignIdeRepository
) {
    private val client = OkHttpClient.Builder()
        .addInterceptor(AgentNetworkEgressMonitor.createOkHttpInterceptor("Forge GitHub DevOps"))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val repoSlugRegex = Regex("^[a-zA-Z0-9._-]+/[a-zA-Z0-9._-]+$")
    private val branchRegex = Regex("^[a-zA-Z0-9._/-]+$")

    private fun sanitizeRepo(ownerRepo: String): String? {
        val clean = ownerRepo.trim().removePrefix("https://github.com/").removeSuffix(".git").trim('/')
        return if (repoSlugRegex.matches(clean)) clean else null
    }

    private fun sanitizeBranch(branch: String): String? {
        val clean = branch.trim().removePrefix("refs/heads/")
        if (clean.isEmpty() || clean.length > 120 || clean.contains("..") || clean.startsWith("/") || clean.endsWith("/")) {
            return null
        }
        return if (branchRegex.matches(clean)) clean else null
    }

    private fun resolveProviderApiBase(account: GitHubAccountEntity?): Pair<String?, String?> {
        val raw = account?.apiBaseUrl?.trim().orEmpty().ifBlank {
            when (account?.providerType?.uppercase()) {
                "GITLAB" -> "https://gitlab.com/api/v4"
                "BITBUCKET" -> "https://api.bitbucket.org/2.0"
                "GITEA", "FORGEJO" -> "https://codeberg.org/api/v1"
                else -> "https://api.github.com"
            }
        }.trimEnd('/')
        val uri = runCatching { URI(raw) }.getOrNull()
            ?: return null to "Invalid Git provider API URL."
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return null to "Zero-Trust requires strict HTTPS for Git provider endpoints."
        }
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank() || host == "localhost" || host == "127.0.0.1" || host == "::1" ||
            host.startsWith("169.254.") || host == "metadata.google.internal" ||
            host.endsWith(".local") || ZeroTrustGuard.isRfc1918PrivateIpv4(host)
        ) {
            return null to "Blocked internal/private Git API host ($host) by Zero-Trust policy."
        }
        return raw to null
    }

    private suspend fun resolveAuthorizedToken(
        settings: SovereignSettings,
        target: String,
        account: GitHubAccountEntity?
    ): Pair<String?, String?> {
        val provider = account?.providerType ?: "GITHUB"
        val actor = if (account != null) "GIT_OPS[$provider:${account.label}]" else "GIT_OPS"
        if (settings.airGapEnforced) {
            val reason = "Blocked by Master Air-Gap Switch. Disable Air-Gap to sync with $provider."
            repository.logAudit("EGRESS_BLOCK", actor, target, "DENY", reason)
            repository.appendCryptoAudit("GIT_CREDENTIAL", actor, target, "DENY", reason, accountId = account?.enterpriseAccountId ?: 0L)
            AgentNetworkEgressMonitor.recordBlockedAttempt("Forge GitHub DevOps", target, reason)
            return null to reason
        }
        if (account != null) {
            if (!account.allowEgress) {
                val reason = "$provider account '${account.label}' egress is locked OFF. Authorize egress on '${account.label}' in Enterprise > GitHub & Deploy."
                repository.logAudit("EGRESS_BLOCK", actor, target, "DENY", reason)
                repository.appendCryptoAudit("GIT_CREDENTIAL", actor, target, "DENY", reason, accountId = account.enterpriseAccountId)
                AgentNetworkEgressMonitor.recordBlockedAttempt("Forge GitHub DevOps", target, reason)
                return null to reason
            }
            if (account.personalAccessToken.isBlank()) {
                return null to "$provider account '${account.label}' is missing a Personal Access Token."
            }
            val decrypted = SovereignCryptoVault.decryptToken(account.personalAccessToken)
            if (decrypted.isBlank()) {
                return null to "Failed to decrypt Android Keystore token for '${account.label}'. Re-enter the token in Settings."
            }
            repository.logAudit(
                "EGRESS_ALLOW",
                actor,
                target,
                "ALLOW",
                "Authorized TLS request via encrypted $provider account '${account.label}'"
            )
            repository.appendCryptoAudit(
                eventType = "GIT_CREDENTIAL",
                actor = actor,
                target = target,
                verdict = "ALLOW",
                payloadSummary = "In-memory Keystore decrypt authorized for ${account.providerType} account '${account.label}'",
                accountId = account.enterpriseAccountId
            )
            return decrypted to null
        }
        // Fallback only if legacy single-token settings are explicitly configured and authorized
        if (settings.allowGithubEgress && settings.githubToken.isNotBlank()) {
            repository.logAudit("EGRESS_ALLOW", actor, target, "ALLOW", "Authorized TLS request to api.github.com")
            return SovereignCryptoVault.decryptToken(settings.githubToken) to null
        }
        val reason = "No Git provider account assigned to this project. Add an account in Enterprise > GitHub & Deploy and assign it to this project."
        repository.logAudit("EGRESS_BLOCK", actor, target, "DENY", reason)
        return null to reason
    }

    private fun gitProviderRequest(url: String, token: String, providerType: String = "GITHUB"): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "Aegis-Sovereign-IDE/3.1")
        when (providerType.uppercase()) {
            "GITLAB" -> builder.header("PRIVATE-TOKEN", token)
            "GITEA", "FORGEJO" -> builder.header("Authorization", "token $token")
            "BITBUCKET", "CUSTOM_GIT" -> builder.header("Authorization", "Bearer $token")
            else -> builder
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("Authorization", "Bearer $token")
        }
        return builder
    }

    private fun githubRequest(url: String, token: String): Request.Builder =
        gitProviderRequest(url, token, "GITHUB")

    suspend fun verifyAccount(
        settings: SovereignSettings,
        account: GitHubAccountEntity? = null
    ): GitHubResult<String> = withContext(Dispatchers.IO) {
        val (baseUrl, baseErr) = resolveProviderApiBase(account)
        if (baseErr != null || baseUrl == null) {
            return@withContext GitHubResult.BlockedByZeroTrust(baseErr ?: "Invalid API base")
        }
        val provider = account?.providerType?.uppercase() ?: "GITHUB"
        val verifyUrl = when (provider) {
            "GITLAB" -> "$baseUrl/user"
            "BITBUCKET" -> "$baseUrl/user"
            else -> "$baseUrl/user"
        }
        val (token, blocked) = resolveAuthorizedToken(settings, verifyUrl, account)
        if (blocked != null || token == null) {
            if (account != null) {
                repository.updateGitHubAccountVerification(account.id, account.verifiedLogin, "BLOCKED", blocked ?: "Blocked")
            }
            return@withContext GitHubResult.BlockedByZeroTrust(blocked ?: "Blocked")
        }
        try {
            val req = gitProviderRequest(verifyUrl, token, provider).get().build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val err = "$provider auth failed (HTTP ${res.code}): ${parseGitHubMessage(body)}"
                    if (account != null) {
                        repository.updateGitHubAccountVerification(account.id, account.verifiedLogin, "ERROR", err)
                    }
                    return@withContext GitHubResult.Error(err)
                }
                val json = JSONObject(body)
                val login = json.optString("login")
                    .ifBlank { json.optString("username") }
                    .ifBlank { json.optString("nickname", "verified") }
                val repos = json.optInt("public_repos", 0) + json.optInt("total_private_repos", 0)
                val labelPrefix = if (account != null) "[${account.providerType}:${account.label}] " else ""
                val msg = "${labelPrefix}Authenticated as @$login" + if (repos > 0) " ($repos repos accessible)" else ""
                if (account != null) {
                    repository.updateGitHubAccountVerification(account.id, login, "VERIFIED", msg)
                }
                GitHubResult.Success(login, msg)
            }
        } catch (e: Exception) {
            val err = "$provider connection failed: ${e.message}"
            if (account != null) {
                repository.updateGitHubAccountVerification(account.id, account.verifiedLogin, "ERROR", err)
            }
            GitHubResult.Error(err)
        }
    }

    suspend fun listRepositories(
        settings: SovereignSettings,
        account: GitHubAccountEntity? = null
    ): GitHubResult<List<GitHubRepoSummary>> =
        withContext(Dispatchers.IO) {
            val (baseUrl, baseErr) = resolveProviderApiBase(account)
            if (baseErr != null || baseUrl == null) {
                return@withContext GitHubResult.BlockedByZeroTrust(baseErr ?: "Invalid API base")
            }
            val provider = account?.providerType?.uppercase() ?: "GITHUB"
            val url = when (provider) {
                "GITLAB" -> "$baseUrl/projects?membership=true&per_page=25&order_by=updated_at"
                "BITBUCKET" -> "$baseUrl/repositories?role=member&pagelen=25"
                "GITEA", "FORGEJO" -> "$baseUrl/user/repos?limit=25"
                else -> "$baseUrl/user/repos?sort=updated&per_page=25"
            }
            val (token, blocked) = resolveAuthorizedToken(settings, url, account)
            if (blocked != null || token == null) return@withContext GitHubResult.BlockedByZeroTrust(blocked ?: "Blocked")
            try {
                val req = gitProviderRequest(url, token, provider).get().build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext GitHubResult.Error("$provider HTTP ${res.code}: ${parseGitHubMessage(body)}")
                    }
                    val arr = if (provider == "BITBUCKET") {
                        JSONObject(body).optJSONArray("values") ?: JSONArray()
                    } else {
                        JSONArray(body)
                    }
                    val list = mutableListOf<GitHubRepoSummary>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val fullName = o.optString("full_name")
                            .ifBlank { o.optString("path_with_namespace") }
                            .ifBlank { o.optString("name") }
                        val defaultBranch = o.optString("default_branch")
                            .ifBlank { o.optJSONObject("mainbranch")?.optString("name") ?: "main" }
                        val isPriv = if (o.has("private")) o.optBoolean("private", false)
                        else if (o.has("is_private")) o.optBoolean("is_private", false)
                        else o.optString("visibility", "private") == "private"
                        list.add(
                            GitHubRepoSummary(
                                fullName = fullName,
                                defaultBranch = defaultBranch.ifBlank { "main" },
                                isPrivate = isPriv,
                                description = o.optString("description", "").ifBlank { "No description" },
                                language = o.optString("language", provider).ifBlank { provider }
                            )
                        )
                    }
                    GitHubResult.Success(list, "Loaded ${list.size} $provider repositories")
                }
            } catch (e: Exception) {
                GitHubResult.Error("Failed to list $provider repos: ${e.message}")
            }
        }

    suspend fun listBranches(
        settings: SovereignSettings,
        ownerRepo: String,
        account: GitHubAccountEntity? = null
    ): GitHubResult<List<GitHubBranchInfo>> =
        withContext(Dispatchers.IO) {
            val cleanRepo = sanitizeRepo(ownerRepo)
                ?: return@withContext GitHubResult.Error("Repository must be in 'owner/repo' format.")
            val url = "https://api.github.com/repos/$cleanRepo/branches?per_page=20"
            val (token, blocked) = resolveAuthorizedToken(settings, url, account)
            if (blocked != null || token == null) return@withContext GitHubResult.BlockedByZeroTrust(blocked ?: "Blocked")
            try {
                val req = githubRequest(url, token).get().build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext GitHubResult.Error("Branches HTTP ${res.code}: ${parseGitHubMessage(body)}")
                    }
                    val arr = JSONArray(body)
                    val out = mutableListOf<GitHubBranchInfo>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val sha = o.optJSONObject("commit")?.optString("sha", "").orEmpty()
                        out.add(
                            GitHubBranchInfo(
                                name = o.optString("name"),
                                sha = sha.take(10),
                                isProtected = o.optBoolean("protected", false)
                            )
                        )
                    }
                    GitHubResult.Success(out, "Loaded ${out.size} branch(es) for $cleanRepo")
                }
            } catch (e: Exception) {
                GitHubResult.Error("Failed to list branches: ${e.message}")
            }
        }

    suspend fun createBranch(
        settings: SovereignSettings,
        ownerRepo: String,
        baseBranch: String,
        newBranch: String,
        account: GitHubAccountEntity? = null
    ): GitHubResult<String> = withContext(Dispatchers.IO) {
        val cleanRepo = sanitizeRepo(ownerRepo)
            ?: return@withContext GitHubResult.Error("Repository must be in 'owner/repo' format.")
        val cleanBase = sanitizeBranch(baseBranch)
            ?: return@withContext GitHubResult.Error("Invalid base branch name.")
        val cleanNew = sanitizeBranch(newBranch)
            ?: return@withContext GitHubResult.Error("Invalid new branch name.")

        val refUrl = "https://api.github.com/repos/$cleanRepo/git/ref/heads/$cleanBase"
        val (token, blocked) = resolveAuthorizedToken(settings, refUrl, account)
        if (blocked != null || token == null) return@withContext GitHubResult.BlockedByZeroTrust(blocked ?: "Blocked")

        try {
            val baseReq = githubRequest(refUrl, token).get().build()
            val baseSha = client.newCall(baseReq).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext GitHubResult.Error("Base branch '$cleanBase' lookup failed (HTTP ${res.code}): ${parseGitHubMessage(body)}")
                }
                JSONObject(body).optJSONObject("object")?.optString("sha").orEmpty()
            }
            if (baseSha.isBlank()) {
                return@withContext GitHubResult.Error("Could not resolve commit SHA for base branch '$cleanBase'.")
            }

            val payload = JSONObject()
                .put("ref", "refs/heads/$cleanNew")
                .put("sha", baseSha)
                .toString()
                .toRequestBody(jsonMedia)
            val createUrl = "https://api.github.com/repos/$cleanRepo/git/refs"
            val createReq = githubRequest(createUrl, token).post(payload).build()
            client.newCall(createReq).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (res.isSuccessful) {
                    GitHubResult.Success(cleanNew, "Created branch '$cleanNew' from '$cleanBase' (${baseSha.take(7)})")
                } else if (res.code == 422 && body.contains("Reference already exists", ignoreCase = true)) {
                    GitHubResult.Success(cleanNew, "Branch '$cleanNew' already exists; targeting existing ref.")
                } else {
                    GitHubResult.Error("Branch creation failed (HTTP ${res.code}): ${parseGitHubMessage(body)}")
                }
            }
        } catch (e: Exception) {
            GitHubResult.Error("Create branch error: ${e.message}")
        }
    }

    suspend fun listPullRequests(
        settings: SovereignSettings,
        ownerRepo: String,
        account: GitHubAccountEntity? = null
    ): GitHubResult<List<GitHubPullRequestInfo>> =
        withContext(Dispatchers.IO) {
            val cleanRepo = sanitizeRepo(ownerRepo)
                ?: return@withContext GitHubResult.Error("Repository must be in 'owner/repo' format.")
            val url = "https://api.github.com/repos/$cleanRepo/pulls?state=open&per_page=15"
            val (token, blocked) = resolveAuthorizedToken(settings, url, account)
            if (blocked != null || token == null) return@withContext GitHubResult.BlockedByZeroTrust(blocked ?: "Blocked")
            try {
                val req = githubRequest(url, token).get().build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext GitHubResult.Error("PR list HTTP ${res.code}: ${parseGitHubMessage(body)}")
                    }
                    val arr = JSONArray(body)
                    val out = mutableListOf<GitHubPullRequestInfo>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        out.add(
                            GitHubPullRequestInfo(
                                number = o.optInt("number"),
                                title = o.optString("title"),
                                state = o.optString("state", "open"),
                                headRef = o.optJSONObject("head")?.optString("ref", "").orEmpty(),
                                baseRef = o.optJSONObject("base")?.optString("ref", "main").orEmpty(),
                                htmlUrl = o.optString("html_url"),
                                author = o.optJSONObject("user")?.optString("login", "unknown").orEmpty()
                            )
                        )
                    }
                    GitHubResult.Success(out, "Found ${out.size} open PR(s)")
                }
            } catch (e: Exception) {
                GitHubResult.Error("Failed to list pull requests: ${e.message}")
            }
        }

    suspend fun createPullRequest(
        settings: SovereignSettings,
        ownerRepo: String,
        title: String,
        bodyText: String,
        headBranch: String,
        baseBranch: String,
        account: GitHubAccountEntity? = null
    ): GitHubResult<GitHubPullRequestInfo> = withContext(Dispatchers.IO) {
        val cleanRepo = sanitizeRepo(ownerRepo)
            ?: return@withContext GitHubResult.Error("Repository must be in 'owner/repo' format.")
        val cleanHead = sanitizeBranch(headBranch)
            ?: return@withContext GitHubResult.Error("Invalid head branch name.")
        val cleanBase = sanitizeBranch(baseBranch)
            ?: return@withContext GitHubResult.Error("Invalid base branch name.")
        if (cleanHead == cleanBase) {
            return@withContext GitHubResult.Error("Head branch and base branch must differ to open a Pull Request.")
        }

        val url = "https://api.github.com/repos/$cleanRepo/pulls"
        val (token, blocked) = resolveAuthorizedToken(settings, url, account)
        if (blocked != null || token == null) return@withContext GitHubResult.BlockedByZeroTrust(blocked ?: "Blocked")

        try {
            val payload = JSONObject()
                .put("title", title.trim().ifBlank { "Aegis Autonomous Ops PR ($cleanHead)" }.take(140))
                .put("body", bodyText.take(8000))
                .put("head", cleanHead)
                .put("base", cleanBase)
                .toString()
                .toRequestBody(jsonMedia)
            val req = githubRequest(url, token).post(payload).build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext GitHubResult.Error("PR creation failed (HTTP ${res.code}): ${parseGitHubMessage(raw)}")
                }
                val o = JSONObject(raw)
                val info = GitHubPullRequestInfo(
                    number = o.optInt("number"),
                    title = o.optString("title"),
                    state = o.optString("state", "open"),
                    headRef = cleanHead,
                    baseRef = cleanBase,
                    htmlUrl = o.optString("html_url"),
                    author = o.optJSONObject("user")?.optString("login", "aegis-ops").orEmpty()
                )
                GitHubResult.Success(info, "Opened PR #${info.number}: ${info.title}")
            }
        } catch (e: Exception) {
            GitHubResult.Error("Create PR error: ${e.message}")
        }
    }

    suspend fun listWorkflowRuns(
        settings: SovereignSettings,
        ownerRepo: String,
        account: GitHubAccountEntity? = null
    ): GitHubResult<List<GitHubWorkflowRunInfo>> =
        withContext(Dispatchers.IO) {
            val cleanRepo = sanitizeRepo(ownerRepo)
                ?: return@withContext GitHubResult.Error("Repository must be in 'owner/repo' format.")
            val url = "https://api.github.com/repos/$cleanRepo/actions/runs?per_page=10"
            val (token, blocked) = resolveAuthorizedToken(settings, url, account)
            if (blocked != null || token == null) return@withContext GitHubResult.BlockedByZeroTrust(blocked ?: "Blocked")
            try {
                val req = githubRequest(url, token).get().build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext GitHubResult.Error("Actions runs HTTP ${res.code}: ${parseGitHubMessage(raw)}")
                    }
                    val arr = JSONObject(raw).optJSONArray("workflow_runs") ?: JSONArray()
                    val out = mutableListOf<GitHubWorkflowRunInfo>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        out.add(
                            GitHubWorkflowRunInfo(
                                id = o.optLong("id"),
                                name = o.optString("name", "CI Workflow"),
                                status = o.optString("status", "unknown"),
                                conclusion = o.optString("conclusion", "").ifBlank { "pending" },
                                branch = o.optString("head_branch", "main"),
                                event = o.optString("event", "push"),
                                htmlUrl = o.optString("html_url"),
                                createdAt = o.optString("created_at")
                            )
                        )
                    }
                    GitHubResult.Success(out, "Loaded ${out.size} GitHub Actions run(s)")
                }
            } catch (e: Exception) {
                GitHubResult.Error("Failed to fetch Actions runs: ${e.message}")
            }
        }

    suspend fun triggerWorkflowDispatch(
        settings: SovereignSettings,
        ownerRepo: String,
        workflowFileOrId: String,
        refBranch: String,
        inputs: Map<String, String> = emptyMap(),
        account: GitHubAccountEntity? = null
    ): GitHubResult<String> = withContext(Dispatchers.IO) {
        val cleanRepo = sanitizeRepo(ownerRepo)
            ?: return@withContext GitHubResult.Error("Repository must be in 'owner/repo' format.")
        val cleanRef = sanitizeBranch(refBranch)
            ?: return@withContext GitHubResult.Error("Invalid branch ref for workflow dispatch.")
        val cleanWf = workflowFileOrId.trim().substringAfterLast('/')
        if (cleanWf.isBlank() || !Regex("^[a-zA-Z0-9._-]+$").matches(cleanWf)) {
            return@withContext GitHubResult.Error("Workflow file/ID must be a safe filename (e.g. aegis-ci.yml).")
        }

        val url = "https://api.github.com/repos/$cleanRepo/actions/workflows/$cleanWf/dispatches"
        val (token, blocked) = resolveAuthorizedToken(settings, url, account)
        if (blocked != null || token == null) return@withContext GitHubResult.BlockedByZeroTrust(blocked ?: "Blocked")

        try {
            val payload = JSONObject().put("ref", cleanRef)
            if (inputs.isNotEmpty()) {
                val inObj = JSONObject()
                inputs.forEach { (k, v) -> inObj.put(k, v) }
                payload.put("inputs", inObj)
            }
            val req = githubRequest(url, token)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    GitHubResult.Success("DISPATCHED", "Dispatched workflow '$cleanWf' on $cleanRepo@$cleanRef (HTTP ${res.code})")
                } else {
                    val raw = res.body?.string().orEmpty()
                    GitHubResult.Error("Workflow dispatch HTTP ${res.code}: ${parseGitHubMessage(raw)}")
                }
            }
        } catch (e: Exception) {
            GitHubResult.Error("Workflow dispatch failed: ${e.message}")
        }
    }

    suspend fun listOpenIssues(
        settings: SovereignSettings,
        ownerRepo: String,
        account: GitHubAccountEntity? = null
    ): GitHubResult<List<GitHubIssueInfo>> =
        withContext(Dispatchers.IO) {
            val cleanRepo = sanitizeRepo(ownerRepo)
                ?: return@withContext GitHubResult.Error("Repository must be in 'owner/repo' format.")
            val url = "https://api.github.com/repos/$cleanRepo/issues?state=open&per_page=10"
            val (token, blocked) = resolveAuthorizedToken(settings, url, account)
            if (blocked != null || token == null) return@withContext GitHubResult.BlockedByZeroTrust(blocked ?: "Blocked")
            try {
                val req = githubRequest(url, token).get().build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext GitHubResult.Error("Issues HTTP ${res.code}: ${parseGitHubMessage(raw)}")
                    }
                    val arr = JSONArray(raw)
                    val out = mutableListOf<GitHubIssueInfo>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        if (o.has("pull_request")) continue // exclude PRs from issue list
                        val labelsArr = o.optJSONArray("labels") ?: JSONArray()
                        val labels = mutableListOf<String>()
                        for (j in 0 until labelsArr.length()) {
                            labels.add(labelsArr.getJSONObject(j).optString("name"))
                        }
                        out.add(
                            GitHubIssueInfo(
                                number = o.optInt("number"),
                                title = o.optString("title"),
                                author = o.optJSONObject("user")?.optString("login", "unknown").orEmpty(),
                                labels = labels,
                                htmlUrl = o.optString("html_url")
                            )
                        )
                    }
                    GitHubResult.Success(out, "Fetched ${out.size} open issue(s)")
                }
            } catch (e: Exception) {
                GitHubResult.Error("Failed to fetch issues: ${e.message}")
            }
        }

    suspend fun pullRepositoryIntoWorkspace(
        settings: SovereignSettings,
        projectId: Long,
        ownerRepo: String,
        branch: String,
        account: GitHubAccountEntity? = null
    ): GitHubResult<Int> = withContext(Dispatchers.IO) {
        val cleanRepo = sanitizeRepo(ownerRepo)
            ?: return@withContext GitHubResult.Error("Repository must be in 'owner/repo' format.")
        val cleanBranch = sanitizeBranch(branch)
            ?: return@withContext GitHubResult.Error("Invalid branch name.")
        val baseUrl = "https://api.github.com/repos/$cleanRepo/contents"
        val (token, blocked) = resolveAuthorizedToken(settings, baseUrl, account)
        if (blocked != null || token == null) return@withContext GitHubResult.BlockedByZeroTrust(blocked ?: "Blocked")

        try {
            var imported = 0
            val queue = ArrayDeque<String>()
            queue.add("")

            while (queue.isNotEmpty() && imported < 24) {
                val dirPath = queue.removeFirst()
                val reqUrl = if (dirPath.isEmpty()) "$baseUrl?ref=$cleanBranch" else "$baseUrl/$dirPath?ref=$cleanBranch"
                val req = githubRequest(reqUrl, token).get().build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val raw = res.body?.string().orEmpty()
                    if (!raw.trim().startsWith("[")) return@use
                    val items = JSONArray(raw)
                    for (i in 0 until items.length()) {
                        if (imported >= 24) break
                        val item = items.getJSONObject(i)
                        val type = item.optString("type")
                        val path = item.optString("path")
                        val size = item.optInt("size", 0)
                        val safePath = ZeroTrustGuard.sanitizeRelativePath(path) ?: continue

                        if (type == "dir" && (safePath == ".github" || safePath == ".github/workflows" || (!safePath.startsWith(".") && safePath != "node_modules" && safePath != "build"))) {
                            queue.add(safePath)
                        } else if (type == "file" && size in 0..160_000 && isTextSourceFile(safePath)) {
                            val fileUrl = "$baseUrl/$safePath?ref=$cleanBranch"
                            val fileReq = githubRequest(fileUrl, token).get().build()
                            client.newCall(fileReq).execute().use { fRes ->
                                if (!fRes.isSuccessful) return@use
                                val fJson = JSONObject(fRes.body?.string().orEmpty())
                                val encoded = fJson.optString("content", "").replace("\n", "")
                                if (encoded.isNotBlank()) {
                                    val decoded = String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8)
                                    repository.saveFile(projectId, safePath, decoded, actor = "GITHUB_PULL")
                                    imported++
                                }
                            }
                        }
                    }
                }
            }
            repository.linkGithubRepo(projectId, cleanRepo, cleanBranch)
            val viaLabel = account?.let { " via [${it.label}]" }.orEmpty()
            GitHubResult.Success(imported, "Pulled $imported source files from $cleanRepo ($cleanBranch)$viaLabel")
        } catch (e: Exception) {
            GitHubResult.Error("Pull failed: ${e.message}")
        }
    }

    suspend fun pushWorkspaceToGitHub(
        settings: SovereignSettings,
        projectId: Long,
        ownerRepo: String,
        branch: String,
        files: List<WorkspaceFileEntity>,
        commitMessage: String,
        maxFiles: Int = 25,
        account: GitHubAccountEntity? = null
    ): GitHubResult<Int> = withContext(Dispatchers.IO) {
        val cleanRepo = sanitizeRepo(ownerRepo)
            ?: return@withContext GitHubResult.Error("Repository must be in 'owner/repo' format.")
        val cleanBranch = sanitizeBranch(branch)
            ?: return@withContext GitHubResult.Error("Invalid branch name.")
        val baseUrl = "https://api.github.com/repos/$cleanRepo/contents"
        val (token, blocked) = resolveAuthorizedToken(settings, baseUrl, account)
        if (blocked != null || token == null) return@withContext GitHubResult.BlockedByZeroTrust(blocked ?: "Blocked")

        try {
            var pushed = 0
            files.take(maxFiles.coerceIn(1, 40)).forEach { file ->
                val safePath = ZeroTrustGuard.sanitizeRelativePath(file.relativePath) ?: return@forEach
                val itemUrl = "$baseUrl/$safePath"
                var existingSha: String? = null
                val getReq = githubRequest("$itemUrl?ref=$cleanBranch", token).get().build()
                client.newCall(getReq).execute().use { res ->
                    if (res.isSuccessful) {
                        existingSha = JSONObject(res.body?.string().orEmpty()).optString("sha").ifBlank { null }
                    }
                }
                val encoded = Base64.encodeToString(file.content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                val payload = JSONObject().apply {
                    put("message", commitMessage.ifBlank { "Aegis Operator commit: $safePath" })
                    put("content", encoded)
                    put("branch", cleanBranch)
                    if (existingSha != null) put("sha", existingSha)
                }
                val putReq = githubRequest(itemUrl, token)
                    .put(payload.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(putReq).execute().use { res ->
                    if (res.isSuccessful) pushed++
                }
            }
            repository.linkGithubRepo(projectId, cleanRepo, cleanBranch)
            val viaLabel = account?.let { " via [${it.label}]" }.orEmpty()
            if (pushed == 0) {
                GitHubResult.Error("No files pushed$viaLabel. Verify PAT 'repo' write scope and branch '$cleanBranch'.")
            } else {
                GitHubResult.Success(pushed, "Pushed $pushed file(s) to $cleanRepo@$cleanBranch$viaLabel")
            }
        } catch (e: Exception) {
            GitHubResult.Error("GitHub push error: ${e.message}")
        }
    }

    suspend fun triggerDeployWebhook(
        settings: SovereignSettings,
        projectName: String,
        commitHash: String
    ): GitHubResult<String> = withContext(Dispatchers.IO) {
        val url = settings.webhookDeployUrl.trim()
        if (url.isBlank()) return@withContext GitHubResult.Error("Configure an HTTPS deploy webhook URL first.")
        if (settings.airGapEnforced) {
            val msg = "Blocked deploy webhook because Master Air-Gap is ON."
            repository.logAudit("EGRESS_BLOCK", "WEBHOOK_DEPLOY", url, "DENY", msg)
            return@withContext GitHubResult.BlockedByZeroTrust(msg)
        }
        val uri = runCatching { URI(url) }.getOrNull()
        val host = uri?.host?.lowercase().orEmpty()
        if (uri == null || uri.scheme?.lowercase() != "https" || isBlockedInternalHost(host)) {
            return@withContext GitHubResult.BlockedByZeroTrust("Deploy webhooks require a valid external https:// endpoint (private/loopback/metadata hosts blocked).")
        }
        repository.logAudit("EGRESS_ALLOW", "WEBHOOK_DEPLOY", host, "ALLOW", "Triggered deployment hook for $projectName")
        try {
            val body = JSONObject()
                .put("source", "Aegis-IDE")
                .put("project", projectName)
                .put("snapshot", commitHash)
                .toString()
                .toRequestBody(jsonMedia)
            val req = Request.Builder().url(url).post(body).build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    GitHubResult.Success("HTTP ${res.code}", "Deploy hook triggered successfully (HTTP ${res.code})")
                } else {
                    GitHubResult.Error("Webhook returned HTTP ${res.code}")
                }
            }
        } catch (e: Exception) {
            GitHubResult.Error("Webhook failed: ${e.message}")
        }
    }

    private fun isBlockedInternalHost(host: String): Boolean {
        if (host.isBlank()) return true
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "0.0.0.0") return true
        if (host.startsWith("169.254.") || host == "metadata.google.internal" || host.endsWith(".local")) return true
        return ZeroTrustGuard.isRfc1918PrivateIpv4(host)
    }

    private fun parseGitHubMessage(raw: String): String {
        return runCatching { JSONObject(raw).optString("message", raw.take(120)) }.getOrDefault(raw.take(120))
    }

    private fun isTextSourceFile(path: String): Boolean {
        val ext = path.substringAfterLast('.', "").lowercase()
        return ext in setOf("html", "htm", "css", "js", "ts", "tsx", "jsx", "kt", "kts", "java", "py", "json", "md", "xml", "yaml", "yml", "txt", "sh", "sql", "gradle", "toml", "dockerfile")
    }
}

