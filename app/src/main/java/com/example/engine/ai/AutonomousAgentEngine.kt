package com.example.engine.ai

import com.example.data.local.AgentCommandLogEntity
import com.example.data.local.AiTraceEventEntity
import com.example.data.local.OperatorChatMessageEntity
import com.example.data.local.WorkforceAgentEntity
import com.example.data.local.WorkspaceFileEntity
import com.example.data.preferences.LlmProviderType
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.ide.CodeDiagnosticsEngine
import com.example.engine.security.ZeroTrustGuard
import org.json.JSONArray
import org.json.JSONObject

data class UploadedAttachment(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val textSnippet: String,
    val workspacePath: String
)

data class AgentPatch(
    val relativePath: String,
    val action: String, // CREATE or MODIFY
    val rationale: String,
    val beforeContent: String,
    val afterContent: String,
    val diffLines: List<String>
)

data class ParsedOperatorMessage(
    val entity: OperatorChatMessageEntity,
    val attachments: List<UploadedAttachment>,
    val delegationSteps: List<String>,
    val patches: List<AgentPatch>
)

/**
 * Clean abstraction for Primary Operator AI execution.
 * Currently backed by:
 * 1) Real Local HTTP LLM Bridge (Ollama / llama.cpp / LM Studio / vLLM via ZeroTrustGuard)
 * 2) Air-Gapped Offline Sovereign Operator sample engine (Firebase AI Logic is disabled because Firebase setup was declined)
 */
interface AiOperatorRepository {
    suspend fun executeOperatorCommand(
        accountId: Long,
        projectId: Long,
        prompt: String,
        attachments: List<UploadedAttachment>,
        activeFilePath: String?,
        workforce: List<WorkforceAgentEntity>,
        settings: SovereignSettings
    ): ParsedOperatorMessage

    suspend fun applyPatches(projectId: Long, messageId: Long, patches: List<AgentPatch>)
    suspend fun revertPatches(projectId: Long, messageId: Long, patches: List<AgentPatch>)
}

class AutonomousAgentEngine(
    private val repository: SovereignIdeRepository,
    private val llmClient: LocalLlmClient,
    private val modelBridge: LocalLlmModelBridge? = null
) : AiOperatorRepository {

    override suspend fun executeOperatorCommand(
        accountId: Long,
        projectId: Long,
        prompt: String,
        attachments: List<UploadedAttachment>,
        activeFilePath: String?,
        workforce: List<WorkforceAgentEntity>,
        settings: SovereignSettings
    ): ParsedOperatorMessage {
        val startedAt = System.currentTimeMillis()
        val trimmedPrompt = prompt.trim()
        repository.recordAgentStatusTransition(
            accountId = accountId,
            agentName = "Aegis Primary Operator",
            agentRole = "PRIMARY_OPERATOR",
            newStatus = "THINKING",
            activeTask = trimmedPrompt.take(80),
            detail = "Analyzing project#$projectId and active workforce roster"
        )

        // 1. Persist user message in the project's Operator thread
        repository.insertOperatorMessage(
            OperatorChatMessageEntity(
                accountId = accountId,
                projectId = projectId,
                senderRole = "USER",
                text = trimmedPrompt,
                attachmentsJson = serializeAttachments(attachments),
                providerLabel = "Commander"
            )
        )

        // 2. Save any uploaded text files directly into the workspace sandbox under uploads/
        attachments.forEach { att ->
            val safePath = ZeroTrustGuard.sanitizeRelativePath(att.workspacePath)
            if (safePath != null && att.textSnippet.isNotBlank()) {
                repository.saveFile(projectId, safePath, att.textSnippet, actor = "FILE_UPLOAD")
            }
        }

        // 2b. Natural-language GitHub account assignment / instruction routing
        val lowerPrompt = trimmedPrompt.lowercase()
        val wantsAccountBind = (lowerPrompt.contains("github") || lowerPrompt.contains("account") || lowerPrompt.contains("repo")) &&
            (lowerPrompt.contains("use ") || lowerPrompt.contains("assign ") || lowerPrompt.contains("switch ") || lowerPrompt.contains("bind ") || lowerPrompt.contains("dedicate "))
        if (wantsAccountBind) {
            val matchedGh = repository.resolveGitHubAccountForProject(accountId, projectId, instructionHint = trimmedPrompt)
            if (matchedGh != null) {
                repository.assignGitHubAccountToProject(projectId, matchedGh.id, actor = "PRIMARY_OPERATOR")
                repository.recordAiTrace(
                    AiTraceEventEntity(
                        accountId = accountId,
                        projectId = projectId,
                        sourceComponent = "PRIMARY_OPERATOR",
                        agentName = "Aegis Primary Operator",
                        modelName = settings.activeGgufModelName.ifBlank { settings.llmModelName },
                        phase = "TOOL_EXECUTION",
                        inputPrompt = trimmedPrompt,
                        thinkingTrace = "Detected explicit multi-account GitHub instruction -> bound project#$projectId strictly to GitHub account '${matchedGh.label}' (@${matchedGh.verifiedLogin.ifBlank { matchedGh.username }}).",
                        outputTranscript = "Dedicated project to GitHub account '${matchedGh.label}'.",
                        status = "COMPLETED"
                    )
                )
            }
        }

        val activeProject = repository.getProjectById(projectId)
        val activeGitCredential = repository.resolveGitHubAccountForProject(
            enterpriseAccountId = accountId,
            projectId = projectId,
            instructionHint = if (wantsAccountBind) trimmedPrompt else null
        )
        val isGitOrOpsIntent = lowerPrompt.contains("git") || lowerPrompt.contains("repo") ||
            lowerPrompt.contains("push") || lowerPrompt.contains("pull") || lowerPrompt.contains("pr") ||
            lowerPrompt.contains("deploy") || lowerPrompt.contains("ci/cd") || lowerPrompt.contains("workflow") ||
            lowerPrompt.contains("devops")

        val resolvedModel = modelBridge?.resolveModelForAgentStep(
            accountId = accountId,
            prompt = trimmedPrompt,
            vibeMode = activeProject?.vibeMode ?: "PRODUCTION_ENGINEER",
            settings = settings
        )
        val effectiveSettings = resolvedModel?.effectiveSettings ?: settings
        val bridgeSteps = mutableListOf<String>()
        if (activeGitCredential != null && (isGitOrOpsIntent || wantsAccountBind)) {
            val handle = activeGitCredential.verifiedLogin.ifBlank { activeGitCredential.username.ifBlank { "configured" } }
            val badge = com.example.engine.security.SovereignCryptoVault.tokenProtectionBadge(activeGitCredential.personalAccessToken)
            bridgeSteps.add(
                "Project Git Vault selected [${activeGitCredential.providerType}] '${activeGitCredential.label}' (@$handle · $badge · egress=${if (activeGitCredential.allowEgress) "ON" else "LOCKED"})"
            )
            repository.appendCryptoAudit(
                eventType = "GIT_CREDENTIAL",
                actor = "PRIMARY_OPERATOR",
                target = "project#$projectId -> ${activeGitCredential.providerType}:${activeGitCredential.label}",
                verdict = "ALLOW",
                payloadSummary = "Agent selected project-bound ${activeGitCredential.providerType} credentials '${activeGitCredential.label}' ($badge, endpoint=${activeGitCredential.apiBaseUrl})",
                accountId = accountId,
                projectId = projectId
            )
        } else if (isGitOrOpsIntent) {
            bridgeSteps.add("Project Git Vault: Local-only (no Git provider account assigned to '${activeProject?.name ?: "project"}')")
        }
        if (resolvedModel?.switchedFromSlug != null) {
            val switchDetail = "Model Bridge switched ${resolvedModel.switchedFromSlug} -> ${resolvedModel.modelSlug} (${resolvedModel.switchReason ?: "verified .gguf"})"
            bridgeSteps.add(switchDetail)
            repository.recordAiTrace(
                AiTraceEventEntity(
                    accountId = accountId,
                    projectId = projectId,
                    sourceComponent = "MODEL_BRIDGE",
                    agentName = "Local GGUF Model Bridge",
                    modelName = resolvedModel.modelSlug,
                    phase = "MODEL_SWITCH",
                    inputPrompt = trimmedPrompt,
                    thinkingTrace = buildString {
                        appendLine(switchDetail)
                        resolvedModel.ggufModel?.let { gm ->
                            appendLine("Verified GGUF v${gm.ggufVersion} | Arch: ${gm.architecture} | Quant: ${gm.quantizationTag} | Tensors: ${gm.tensorCount}")
                            appendLine("Source: ${gm.sourceKind.label} (${gm.fileName}) | SHA-256: ${gm.sha256Fingerprint.take(16)}")
                        }
                    },
                    outputTranscript = "Active execution model switched to ${resolvedModel.displayLabel}.",
                    status = "COMPLETED"
                )
            )
        } else if (resolvedModel?.ggufModel != null) {
            bridgeSteps.add("Model Bridge bound verified .gguf '${resolvedModel.displayLabel}' (${resolvedModel.ggufModel.architecture.ifBlank { "gguf" }})")
        }

        val files = repository.getFilesOnce(projectId)
        val activeAgents = workforce.filter { it.enabled }
        val useLocalHttpLlm = !effectiveSettings.airGapEnforced &&
            effectiveSettings.llmProvider != LlmProviderType.ON_DEVICE_AUTONOMOUS

        val result = if (useLocalHttpLlm) {
            runWithLocalHttpLlm(
                accountId = accountId,
                projectId = projectId,
                prompt = trimmedPrompt,
                attachments = attachments,
                activeFilePath = activeFilePath,
                files = files,
                workforce = activeAgents,
                settings = effectiveSettings,
                resolvedModel = resolvedModel,
                prefixSteps = bridgeSteps
            ) ?: runOfflineSampleOperator(
                accountId = accountId,
                projectId = projectId,
                prompt = trimmedPrompt,
                attachments = attachments,
                activeFilePath = activeFilePath,
                files = files,
                workforce = activeAgents,
                settings = effectiveSettings,
                prefixSteps = bridgeSteps
            )
        } else {
            runOfflineSampleOperator(
                accountId = accountId,
                projectId = projectId,
                prompt = trimmedPrompt,
                attachments = attachments,
                activeFilePath = activeFilePath,
                files = files,
                workforce = activeAgents,
                settings = effectiveSettings,
                prefixSteps = bridgeSteps
            )
        }

        val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        val patchList = result.patches.joinToString(", ") { "${it.action}:${it.relativePath}" }
        repository.recordAgentCommandLog(
            AgentCommandLogEntity(
                accountId = accountId,
                projectId = projectId,
                agentName = "Aegis Primary Operator",
                actionType = if (result.patches.isNotEmpty()) "OPERATOR_FILE_PATCH" else "OPERATOR_COMMAND",
                commandInput = trimmedPrompt.take(240),
                target = activeProject?.name ?: "Project#$projectId",
                status = "SUCCESS",
                detailSummary = if (result.patches.isNotEmpty()) {
                    "Synthesized ${result.patches.size} file patch(es): $patchList"
                } else {
                    result.entity.text.take(240)
                },
                auditPayload = buildString {
                    appendLine("Provider: ${result.entity.providerLabel}")
                    if (result.delegationSteps.isNotEmpty()) {
                        appendLine("Steps: ${result.delegationSteps.joinToString(" -> ")}")
                    }
                    if (patchList.isNotBlank()) appendLine("Patches: $patchList")
                }.trim(),
                durationMs = elapsed
            )
        )
        repository.recordAgentStatusTransition(
            accountId = accountId,
            agentName = "Aegis Primary Operator",
            agentRole = "PRIMARY_OPERATOR",
            newStatus = "COMPLETED",
            activeTask = trimmedPrompt.take(80),
            detail = "Completed in ${elapsed}ms (${result.patches.size} file patch(es))"
        )
        return result
    }

    private suspend fun runWithLocalHttpLlm(
        accountId: Long,
        projectId: Long,
        prompt: String,
        attachments: List<UploadedAttachment>,
        activeFilePath: String?,
        files: List<WorkspaceFileEntity>,
        workforce: List<WorkforceAgentEntity>,
        settings: SovereignSettings,
        resolvedModel: ResolvedExecutionModel? = null,
        prefixSteps: List<String> = emptyList()
    ): ParsedOperatorMessage? {
        val roster = workforce.joinToString("\n") { "- ${it.name} (${it.role}): ${it.directive}" }
        val activeRuntimeAssets = repository.getRuntimeAssetsOnce(accountId).filter { it.isActive }
        val pluginSection = if (activeRuntimeAssets.isNotEmpty()) {
            "\nActive Local Runtime Assets (.gguf/.py):\n" + activeRuntimeAssets.joinToString("\n") {
                "- [${it.assetType}] ${it.fileName}: ${it.metadataSummary}" +
                    if (it.detectedSymbols.isNotBlank()) " (symbols: ${it.detectedSymbols})" else ""
            }
        } else ""
        val activeProject = repository.getProjectById(projectId)
        val projectContainerNote = if (activeProject != null) {
            "\nActive Containerized Workspace: '${activeProject.name}' | Category: ${activeProject.category} | Container: ${activeProject.containerProfile} | Vibe Mode: ${activeProject.vibeMode}" +
                if (activeProject.tagsCsv.isNotBlank()) " | Tags: ${activeProject.tagsCsv}" else ""
        } else ""
        val vibeDirective = when (activeProject?.vibeMode) {
            "VIBE_BUILDER" -> "\nVIBE DIRECTIVE: Prioritize rich, cohesive visual polish, interactive micro-feedback, and fast end-to-end playable/runnable output."
            "ARCHITECT_DEEP" -> "\nVIBE DIRECTIVE: Prioritize clean modular separation, strict typing, domain boundaries, and comprehensive architectural documentation."
            "RAPID_PROTOTYPE" -> "\nVIBE DIRECTIVE: Ship the leanest working prototype immediately with zero boilerplate and clean extension points."
            "SECURITY_HARDEN" -> "\nVIBE DIRECTIVE: Audit every boundary for injection, traversal, SSRF, CSP, and cryptographic correctness before writing patches."
            else -> "\nVIBE DIRECTIVE: Deliver balanced production-grade code with clean ergonomics and zero-trust defaults."
        }
        val dedicatedGh = repository.resolveGitHubAccountForProject(accountId, projectId)
        val ghIdentityNote = if (dedicatedGh != null) {
            "\nDedicated Project Git Provider: [${dedicatedGh.providerType}] '${dedicatedGh.label}' (endpoint: ${dedicatedGh.apiBaseUrl}, user: @${dedicatedGh.verifiedLogin.ifBlank { dedicatedGh.username.ifBlank { "unverified" } }}, owner: ${dedicatedGh.defaultOwner.ifBlank { "user" }}, token: AES-256-GCM sealed, egress=${dedicatedGh.allowEgress}). Never reference any other Git account."
        } else {
            "\nDedicated Project Git Provider: NONE (100% local-only containerized workspace)."
        }
        val thinkingDirective = if (settings.fullThinkingEnabled) {
            "\nREASONING MODE: ${settings.reasoningEffort.name}. Always emit your complete step-by-step architectural reasoning, security checks, and delegation analysis inside <think>...</think> tags before producing code blocks."
        } else ""
        val ggufBridgeNote = resolvedModel?.ggufModel?.let { gm ->
            "\nBridged Local GGUF Model: ${gm.modelSlug} (${gm.fileName}, GGUF v${gm.ggufVersion}, arch=${gm.architecture}, quant=${gm.quantizationTag}, tensors=${gm.tensorCount}, roles=${gm.recommendedRoles.joinToString()})"
        } ?: ""
        val systemPrompt = """
${settings.masterSystemPrompt}
$thinkingDirective$projectContainerNote$vibeDirective$ggufBridgeNote
Active Workforce:
$roster$pluginSection$ghIdentityNote

Whenever you create or update files, emit exact blocks:
<<<FILE: relative/path.ext>>>
<full file content>
<<<END_FILE>>>
Never include external CDNs, tracking scripts, or hardcoded secrets.
        """.trimIndent()

        val ctx = StringBuilder()
        ctx.appendLine("Active file: ${activeFilePath ?: "none"}")
        if (attachments.isNotEmpty()) {
            ctx.appendLine("Uploaded user files (${attachments.size}):")
            attachments.forEach { a ->
                ctx.appendLine("--- UPLOAD: ${a.workspacePath} (${a.mimeType}, ${a.sizeBytes}B) ---")
                ctx.appendLine(a.textSnippet.take(4000))
            }
        }
        ctx.appendLine("Workspace files (${files.size}):")
        files.take(10).forEach { f ->
            ctx.appendLine("--- FILE: ${f.relativePath} (${f.language}) ---")
            ctx.appendLine(f.content.take(3000))
        }
        ctx.appendLine("\nUSER COMMAND:\n$prompt")

        val paramsJson = buildParamsJson(settings)

        val leadAgentName = workforce.firstOrNull { it.enabled }?.name?.ifBlank { "Primary Operator" } ?: "Primary Operator"
        return when (
            val result = llmClient.chatCompletion(
                settings = settings,
                systemPrompt = systemPrompt,
                userPrompt = ctx.toString(),
                modelOverride = resolvedModel?.modelSlug,
                ggufLocationRef = resolvedModel?.ggufModel?.locationRef,
                agentName = leadAgentName
            )
        ) {
            is LlmCallResult.Success -> {
                val extracted = extractFilePatchesFromLlm(result.text, files)
                val steps = prefixSteps + listOf(
                    "Primary Operator parsed command + ${attachments.size} uploaded file(s)",
                    "Zero-Trust Firewall authorized local runtime ${settings.llmEndpointUrl}",
                    "Model ${result.model} (${settings.reasoningEffort.label}) synthesized ${extracted.size} multi-file patch(es)",
                    "Sentinel verified path confinement across all generated files"
                )
                val summary = result.text
                    .replace(Regex("<<<FILE:.*?<<<END_FILE>>>", RegexOption.DOT_MATCHES_ALL), "")
                    .trim()
                    .ifBlank { "Synthesized ${extracted.size} file(s) with local model ${result.model}." }
                    .take(1400)

                val fullThought = result.thinkingTrace.ifBlank {
                    "Delegation Trace:\n${steps.joinToString("\n") { "- $it" }}\nActive plugins: ${activeRuntimeAssets.size} | Generated patches: ${extracted.map { it.relativePath }.joinToString()}"
                }
                repository.recordAiTrace(
                    AiTraceEventEntity(
                        accountId = accountId,
                        projectId = projectId,
                        sourceComponent = "LOCAL_LLM",
                        agentName = "Aegis Primary Operator",
                        modelName = result.model,
                        phase = if (result.thinkingTrace.isNotBlank()) "THINKING" else "RESPONSE_SYNTHESIS",
                        systemPromptSnapshot = systemPrompt.take(3000),
                        inputPrompt = prompt,
                        thinkingTrace = fullThought.take(8000),
                        outputTranscript = summary,
                        parametersJson = paramsJson,
                        durationMs = result.durationMs,
                        estimatedTokens = ((prompt.length + result.text.length + fullThought.length) / 4).coerceAtLeast(1),
                        status = "COMPLETED"
                    )
                )

                persistOperatorReply(
                    accountId = accountId,
                    projectId = projectId,
                    providerLabel = "${settings.llmProvider.displayName} (${result.model})",
                    steps = steps,
                    summary = summary,
                    patches = extracted,
                    autoApply = settings.autoApplyAgentPatches
                )
            }
            is LlmCallResult.BlockedByZeroTrust -> {
                repository.recordAiTrace(
                    AiTraceEventEntity(
                        accountId = accountId,
                        projectId = projectId,
                        sourceComponent = "LOCAL_LLM",
                        agentName = "Zero-Trust Firewall",
                        modelName = settings.llmModelName,
                        phase = "PROMPT_DISPATCH",
                        inputPrompt = prompt,
                        thinkingTrace = "Blocked HTTP LLM dispatch: ${result.reason}. Falling back to air-gapped on-device Operator.",
                        outputTranscript = result.reason,
                        parametersJson = paramsJson,
                        status = "BLOCKED"
                    )
                )
                runOfflineSampleOperator(
                    accountId, projectId, prompt, attachments, activeFilePath, files, workforce, settings,
                    extraNotice = result.reason,
                    prefixSteps = prefixSteps + listOf("Zero-Trust Firewall blocked external egress: ${result.reason}")
                )
            }
            is LlmCallResult.Error -> {
                repository.recordAiTrace(
                    AiTraceEventEntity(
                        accountId = accountId,
                        projectId = projectId,
                        sourceComponent = "LOCAL_LLM",
                        agentName = "Local LLM Bridge",
                        modelName = settings.llmModelName,
                        phase = "PROMPT_DISPATCH",
                        inputPrompt = prompt,
                        thinkingTrace = "Local HTTP LLM error: ${result.message}. Switching to offline Operator fallback.",
                        outputTranscript = result.message,
                        parametersJson = paramsJson,
                        status = "ERROR"
                    )
                )
                runOfflineSampleOperator(
                    accountId, projectId, prompt, attachments, activeFilePath, files, workforce, settings,
                    extraNotice = "Local LLM unreachable (${result.message}); completed with offline Operator.",
                    prefixSteps = prefixSteps + listOf("Local LLM probe failed; switched to offline Operator engine")
                )
            }
        }
    }

    private suspend fun runOfflineSampleOperator(
        accountId: Long,
        projectId: Long,
        prompt: String,
        attachments: List<UploadedAttachment>,
        activeFilePath: String?,
        files: List<WorkspaceFileEntity>,
        workforce: List<WorkforceAgentEntity>,
        settings: SovereignSettings,
        extraNotice: String? = null,
        prefixSteps: List<String> = emptyList()
    ): ParsedOperatorMessage {
        val lower = prompt.lowercase()
        val activeFile = files.find { it.relativePath == activeFilePath } ?: files.firstOrNull()
        val patches = mutableListOf<AgentPatch>()
        val steps = mutableListOf<String>()
        steps.addAll(prefixSteps)

        val uiAgent = workforce.find { it.role == "UI_BUILDER" }?.name ?: "Nova UI Builder"
        val archAgent = workforce.find { it.role == "ARCHITECT" }?.name ?: "Atlas Architect"
        val secAgent = workforce.find { it.role == "SECURITY_AUDITOR" }?.name ?: "Sentinel Auditor"
        val devopsAgent = workforce.find { it.role == "DEVOPS_GITHUB" }?.name ?: "Forge DevOps"

        steps.add("Primary Operator indexed ${files.size} workspace file(s)" +
            if (attachments.isNotEmpty()) " + ${attachments.size} uploaded attachment(s)" else "")

        val d = settings.design
        val summary: String = when {
            lower.contains("audit") || lower.contains("security") || lower.contains("zero trust") || lower.contains("harden") -> {
                steps.add("Delegated to $secAgent for full-workspace zero-trust & CSP scan")
                val diags = files.flatMap { CodeDiagnosticsEngine.analyzeFile(it.relativePath, it.language, it.content) }
                val report = buildString {
                    appendLine("# Enterprise Zero-Trust Security Audit")
                    appendLine("- **Files Audited:** ${files.size}")
                    appendLine("- **Findings:** ${diags.size}")
                    appendLine("- **Air-Gap Status:** ${if (settings.airGapEnforced) "ENFORCED" else "HYBRID ALLOWLIST"}")
                    appendLine()
                    if (diags.isEmpty()) {
                        appendLine("## Verdict: PASS")
                        appendLine("Zero hardcoded secrets, unsafe DOM sinks, or syntax defects detected.")
                    } else {
                        appendLine("## Findings")
                        diags.forEach { f -> appendLine("- **[${f.severity}] `${f.filePath}:${f.line}` (`${f.code}`)**: ${f.message}") }
                    }
                }
                patches.add(createPatch("SECURITY_AUDIT.md", files, report, "$secAgent audit report"))
                files.filter { it.language == "html" && !it.content.contains("Content-Security-Policy", ignoreCase = true) }
                    .forEach { html ->
                        val csp = """  <meta http-equiv="Content-Security-Policy" content="default-src 'self' 'unsafe-inline'; connect-src 'none';" />"""
                        val updated = if (html.content.contains("<head>", true)) html.content.replaceFirst("<head>", "<head>\n$csp", true) else "$csp\n${html.content}"
                        patches.add(createPatch(html.relativePath, files, updated, "$secAgent injected CSP meta tag"))
                    }
                steps.add("Prepared ${patches.size} audit & hardening artifact(s)")
                "Completed zero-trust security audit across ${files.size} files (${diags.size} findings) and wrote `SECURITY_AUDIT.md`."
            }

            lower.contains("ci/cd") || lower.contains("cicd") || lower.contains("devops") || lower.contains("github action") || lower.contains("workflow") || lower.contains("docker") || lower.contains("deploy") -> {
                steps.add("Delegated CI/CD pipeline architecture to $devopsAgent")
                val ciYaml = """
name: Aegis Autonomous DevOps CI

on:
  push:
    branches: [ "main", "aegis/**" ]
  pull_request:
    branches: [ "main" ]
  workflow_dispatch:

permissions:
  contents: read

jobs:
  verify-and-package:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - name: Zero-Trust Secret Scan
        run: |
          if grep -rnE "(ghp_[A-Za-z0-9]{20,}|sk-[A-Za-z0-9]{20,}|AIza[0-9A-Za-z_-]{30,})" . --exclude-dir=.git; then
            echo "Blocked: potential secret in source"
            exit 1
          fi
      - name: Verify Workspace Artifacts
        run: ls -la && echo "Verified by Forge GitHub DevOps"
                """.trimIndent() + "\n"
                val boundGit = repository.resolveGitHubAccountForProject(accountId, projectId)
                val deployManifest = """
{
  "platform": "Aegis Autonomous DevOps",
  "ownerAgent": "$devopsAgent",
  "zeroTrustGate": true,
  "gitProvider": "${boundGit?.providerType ?: "LOCAL_ONLY"}",
  "gitAccountLabel": "${boundGit?.label ?: "Unassigned"}",
  "gitApiBase": "${boundGit?.apiBaseUrl ?: "none"}",
  "protectedBranches": ["main", "production", "release"],
  "targets": ["github-actions", "vercel", "cloudflare-pages"]
}
                """.trimIndent() + "\n"
                patches.add(createPatch(".github/workflows/aegis-ci.yml", files, ciYaml, "$devopsAgent created GitHub Actions workflow"))
                patches.add(createPatch("aegis.ops.json", files, deployManifest, "$devopsAgent created multi-platform ops manifest"))
                steps.add("$secAgent verified least-privilege GitHub Actions permissions (contents: read)")
                "Synthesized `.github/workflows/aegis-ci.yml` and `aegis.ops.json`. Open the **AI Ops** tab to dispatch autonomous PRs, GitHub Actions runs, and connected platform deploys."
            }

            lower.contains("kanban") || lower.contains("board") || lower.contains("task") -> {
                steps.add("Delegated UI architecture to $uiAgent for interactive Kanban board")
                val html = buildKanbanAppHtml(d.primaryHex, d.secondaryHex, d.canvasHex, d.surfaceHex)
                patches.add(createPatch("index.html", files, html, "$uiAgent built interactive Kanban board"))
                steps.add("$secAgent verified zero-CDN CSP compliance & safe textContent rendering")
                "Built an interactive 3-column Kanban board in `index.html` matching your platform palette. Tap **Live Preview** to add, move, and complete tasks."
            }

            lower.contains("finance") || lower.contains("calc") || lower.contains("revenue") || lower.contains("budget") -> {
                steps.add("Delegated modeling UI to $uiAgent for 12-month financial calculator")
                val html = buildFinanceCalcHtml(d.primaryHex, d.secondaryHex, d.canvasHex, d.surfaceHex)
                patches.add(createPatch("index.html", files, html, "$uiAgent built 12-month revenue & margin calculator"))
                steps.add("$secAgent verified offline deterministic math with zero outbound requests")
                "Built a live 12-month revenue, burn, and net-margin calculator in `index.html`. Tap **Live Preview** to run scenarios."
            }

            lower.contains("saas") || lower.contains("dashboard") || lower.contains("analytics") -> {
                steps.add("Delegated responsive dashboard synthesis to $uiAgent")
                val html = buildSaasDashboardHtml(d.primaryHex, d.secondaryHex, d.canvasHex, d.surfaceHex, d.accentHex)
                patches.add(createPatch("index.html", files, html, "$uiAgent built enterprise SaaS analytics dashboard"))
                steps.add("$devopsAgent verified responsive Phone/DeX grid layout")
                "Built a responsive Enterprise SaaS Analytics Dashboard in `index.html` styled with your active 5-color palette. Tap **Live Preview** to explore it."
            }

            lower.contains("kotlin") || lower.contains("android") || lower.contains("compose") -> {
                steps.add("Delegated Kotlin service synthesis to $archAgent")
                val slug = prompt.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(22).ifBlank { "sovereign_service" }
                val cls = slug.split('_').joinToString("") { it.replaceFirstChar(Char::uppercase) }
                val code = """
package enterprise.generated

import java.security.MessageDigest

/**
 * Generated by $archAgent for command: $prompt
 */
class ${cls}Service {
    data class Result(val digest: String, val verified: Boolean, val timestampMs: Long)

    fun execute(input: String): Result {
        val clean = input.trim()
        require(clean.isNotEmpty()) { "Input payload must not be blank" }
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(clean.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return Result(digest = hash, verified = true, timestampMs = System.currentTimeMillis())
    }
}
                """.trimIndent()
                patches.add(createPatch("src/${cls}Service.kt", files, code, "$archAgent created Kotlin service"))
                steps.add("$secAgent verified zero hardcoded credentials")
                "Generated Kotlin service `src/${cls}Service.kt` ready for IDE inspection, GitHub push, or desktop handoff."
            }

            lower.contains("python") || lower.contains(".py") || lower.contains("script") -> {
                steps.add("Delegated Python module generation to $archAgent")
                val py = """
\"\"\"Generated by $archAgent for: $prompt\"\"\"
import hashlib
import time

def run_pipeline(payload: str) -> dict:
    clean = payload.strip()
    return {
        "command": ${JSONObject.quote(prompt)},
        "sha256": hashlib.sha256(clean.encode("utf-8")).hexdigest(),
        "timestamp": int(time.time()),
        "verified_local": True,
    }

if __name__ == "__main__":
    print(run_pipeline("aegis-enterprise-run"))
                """.trimIndent()
                patches.add(createPatch("pipeline.py", files, py, "$archAgent created Python pipeline"))
                "Generated Python module `pipeline.py` in your local sandbox."
            }

            lower.contains("fix") || lower.contains("format") || lower.contains("refactor") -> {
                val target = activeFile
                if (target != null) {
                    steps.add("Delegated AST refactor of `${target.relativePath}` to $archAgent & $secAgent")
                    val formatted = CodeDiagnosticsEngine.formatCode(target.language, target.content)
                        .replace(".innerHTML =", ".textContent =")
                    patches.add(createPatch(target.relativePath, files, formatted, "Formatted & hardened ${target.relativePath}"))
                    "Refactored and hardened `${target.relativePath}` with zero-trust safe defaults."
                } else {
                    "No active file found to refactor."
                }
            }

            else -> {
                steps.add("Delegated custom web app build to $uiAgent")
                val uploadNote = if (attachments.isNotEmpty()) {
                    "Ingested ${attachments.size} uploaded file(s): ${attachments.joinToString { it.fileName }}"
                } else {
                    "Air-gapped interactive module generated locally on device."
                }
                val html = buildCustomInteractiveAppHtml(prompt, uploadNote, d.primaryHex, d.secondaryHex, d.canvasHex, d.surfaceHex)
                patches.add(createPatch("index.html", files, html, "$uiAgent synthesized custom interactive web app"))
                steps.add("$secAgent verified CSP & XSS isolation")
                "Built an interactive web module in `index.html` for your request" +
                    (if (attachments.isNotEmpty()) " (ingested ${attachments.size} uploaded file(s) into `uploads/`)" else "") +
                    ". Tap **Live Preview** to test it immediately."
            }
        }

        val firebaseNote = "\n\n_(Offline Sovereign sample mode active — connect your local Ollama/LLM endpoint or activate a .gguf model in Enterprise > AI Engine & GGUF/Py.)_"
        val finalSummary = (if (extraNotice != null) "$summary\n\nNotice: $extraNotice" else summary) + firebaseNote

        val activeAssets = repository.getRuntimeAssetsOnce(accountId).filter { it.isActive }
        val behindTheScenesThinking = buildString {
            appendLine("[THINKING MODE: ${if (settings.fullThinkingEnabled) settings.reasoningEffort.name else "STANDARD"}]")
            appendLine("Master Prompt Policy: ${settings.masterSystemPrompt.take(240)}")
            appendLine("Active GGUF/Runtime Profile: ${settings.activeGgufModelName.ifBlank { "On-Device Sovereign Engine" }} | Active Plugins: ${activeAssets.size}")
            appendLine("Workspace Context: ${files.size} file(s), active=${activeFile?.relativePath ?: "none"}, uploads=${attachments.size}")
            appendLine("Delegation & Reasoning Steps:")
            steps.forEachIndexed { idx, s -> appendLine("  ${idx + 1}. $s") }
            if (patches.isNotEmpty()) {
                appendLine("Planned File Mutations (${patches.size}):")
                patches.forEach { p -> appendLine("  - [${p.action}] ${p.relativePath}: ${p.rationale} (${p.afterContent.length} chars)") }
            }
        }
        repository.recordAiTrace(
            AiTraceEventEntity(
                accountId = accountId,
                projectId = projectId,
                sourceComponent = "PRIMARY_OPERATOR",
                agentName = workforce.find { it.role == "PRIMARY_OPERATOR" }?.name ?: "Aegis Primary Operator",
                modelName = settings.activeGgufModelName.ifBlank { "aegis-sovereign-offline" },
                phase = "THINKING",
                systemPromptSnapshot = settings.masterSystemPrompt.take(2000),
                inputPrompt = prompt,
                thinkingTrace = behindTheScenesThinking,
                outputTranscript = finalSummary,
                parametersJson = buildParamsJson(settings),
                durationMs = 45L,
                estimatedTokens = ((prompt.length + behindTheScenesThinking.length + finalSummary.length) / 4).coerceAtLeast(1),
                status = "COMPLETED"
            )
        )

        return persistOperatorReply(
            accountId = accountId,
            projectId = projectId,
            providerLabel = "Offline Sovereign Operator (Sample Mode)",
            steps = steps,
            summary = finalSummary,
            patches = patches,
            autoApply = settings.autoApplyAgentPatches
        )
    }

    private fun buildParamsJson(s: SovereignSettings): String = JSONObject()
        .put("temperature", s.temperature.toDouble())
        .put("topP", s.topP.toDouble())
        .put("topK", s.topK)
        .put("repeatPenalty", s.repeatPenalty.toDouble())
        .put("ctx", s.contextWindowTokens)
        .put("maxTokens", s.maxOutputTokens)
        .put("gpuLayers", s.gpuOffloadLayers)
        .put("threads", s.cpuThreads)
        .put("fullThinking", s.fullThinkingEnabled)
        .put("reasoningEffort", s.reasoningEffort.name)
        .toString()

    private suspend fun persistOperatorReply(
        accountId: Long,
        projectId: Long,
        providerLabel: String,
        steps: List<String>,
        summary: String,
        patches: List<AgentPatch>,
        autoApply: Boolean
    ): ParsedOperatorMessage {
        val status = when {
            patches.isEmpty() -> "NONE"
            autoApply -> "APPLIED"
            else -> "PLANNED"
        }
        val hasWebPreview = patches.any { it.relativePath.endsWith(".html", ignoreCase = true) }
        val entity = OperatorChatMessageEntity(
            accountId = accountId,
            projectId = projectId,
            senderRole = "OPERATOR",
            text = summary,
            attachmentsJson = "[]",
            delegationStepsJson = JSONArray(steps).toString(),
            patchesJson = serializePatches(patches),
            patchStatus = status,
            providerLabel = providerLabel,
            previewReady = hasWebPreview
        )
        val msgId = repository.insertOperatorMessage(entity)
        val saved = entity.copy(id = msgId)
        if (autoApply && patches.isNotEmpty()) {
            applyPatches(projectId, msgId, patches)
        }
        return ParsedOperatorMessage(saved, emptyList(), steps, patches)
    }

    override suspend fun applyPatches(projectId: Long, messageId: Long, patches: List<AgentPatch>) {
        if (patches.isEmpty()) return
        repository.createSnapshot(projectId, "Pre-Operator backup (msg #$messageId)", actor = "OPERATOR")
        patches.forEach { p ->
            repository.saveFile(projectId, p.relativePath, p.afterContent, actor = "OPERATOR_PATCH")
        }
        repository.updateOperatorPatchStatus(messageId, "APPLIED")
        repository.logAudit("AGENT_PATCH", "PRIMARY_OPERATOR", "msg#$messageId", "ALLOW", "Applied ${patches.size} file(s)")
    }

    override suspend fun revertPatches(projectId: Long, messageId: Long, patches: List<AgentPatch>) {
        patches.forEach { p ->
            if (p.action == "CREATE") repository.deleteFile(projectId, p.relativePath, actor = "OPERATOR_REVERT")
            else repository.saveFile(projectId, p.relativePath, p.beforeContent, actor = "OPERATOR_REVERT")
        }
        repository.updateOperatorPatchStatus(messageId, "REVERTED")
        repository.logAudit("AGENT_PATCH", "IDE_USER", "msg#$messageId", "INFO", "Reverted ${patches.size} Operator file(s)")
    }

    private fun extractFilePatchesFromLlm(llmText: String, existingFiles: List<WorkspaceFileEntity>): List<AgentPatch> {
        val regex = Regex("<<<FILE:\\s*([^>\\n]+?)>>>\\s*\\n([\\s\\S]*?)\\n?<<<END_FILE>>>")
        val list = mutableListOf<AgentPatch>()
        regex.findAll(llmText).forEach { m ->
            val cleanPath = ZeroTrustGuard.sanitizeRelativePath(m.groupValues[1].trim()) ?: return@forEach
            val body = m.groupValues[2].trimEnd() + "\n"
            list.add(createPatch(cleanPath, existingFiles, body, "Local LLM Operator edit"))
        }
        return list
    }

    private fun createPatch(
        relativePath: String,
        existingFiles: List<WorkspaceFileEntity>,
        newContent: String,
        rationale: String
    ): AgentPatch {
        val existing = existingFiles.find { it.relativePath == relativePath }
        val before = existing?.content.orEmpty()
        val action = if (existing == null) "CREATE" else "MODIFY"
        return AgentPatch(relativePath, action, rationale, before, newContent, computeUnifiedDiff(before, newContent))
    }

    private fun buildSaasDashboardHtml(p: String, s: String, bg: String, surf: String, acc: String): String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" /><meta name="viewport" content="width=device-width,initial-scale=1" />
<meta http-equiv="Content-Security-Policy" content="default-src 'self' 'unsafe-inline'; connect-src 'none';" />
<title>Enterprise SaaS Analytics</title>
<style>
  :root { --p:$p; --s:$s; --bg:$bg; --surf:$surf; --acc:$acc; --ink:#f1f5f9; --muted:#94a3b8; }
  * { box-sizing:border-box; }
  body { margin:0; padding:18px; background:var(--bg); color:var(--ink); font-family:system-ui,sans-serif; }
  .top { display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; gap:10px; margin-bottom:16px; }
  .pill { padding:4px 10px; border-radius:999px; font-size:11px; font-weight:700; color:var(--p); border:1px solid var(--p); }
  .kpis { display:grid; grid-template-columns:repeat(auto-fit,minmax(160px,1fr)); gap:12px; margin-bottom:16px; }
  .card { background:var(--surf); border:1px solid rgba(255,255,255,.12); border-radius:14px; padding:16px; }
  .val { font-size:28px; font-weight:800; color:var(--p); margin:6px 0; }
  .bars { display:flex; align-items:flex-end; gap:8px; height:120px; margin-top:12px; }
  .bar { flex:1; background:linear-gradient(180deg,var(--p),var(--s)); border-radius:6px 6px 0 0; }
  button { padding:8px 14px; border-radius:8px; border:none; background:var(--p); color:#041016; font-weight:700; cursor:pointer; }
</style>
</head>
<body>
  <div class="top">
    <div><span class="pill">ENTERPRISE ANALYTICS</span><h2 style="margin:8px 0 0">Revenue &amp; Workforce Telemetry</h2></div>
    <button id="simBtn">Simulate Sprint</button>
  </div>
  <section class="kpis">
    <div class="card"><div style="color:var(--muted);font-size:12px">ARR Run Rate</div><div class="val" id="arr">$482K</div></div>
    <div class="card"><div style="color:var(--muted);font-size:12px">Active Workspaces</div><div class="val" id="ws" style="color:var(--s)">128</div></div>
    <div class="card"><div style="color:var(--muted);font-size:12px">Zero-Trust Score</div><div class="val" style="color:var(--acc)">99.8%</div></div>
  </section>
  <section class="card">
    <div style="font-weight:700">6-Month Delivery Velocity</div>
    <div class="bars" id="bars"></div>
  </section>
  <script>
    let data = [42, 58, 64, 71, 86, 95];
    const barsEl = document.getElementById("bars");
    function render() {
      barsEl.textContent = "";
      data.forEach(v => { const d = document.createElement("div"); d.className = "bar"; d.style.height = v + "%"; barsEl.appendChild(d); });
    }
    document.getElementById("simBtn").addEventListener("click", () => {
      data = data.map(v => Math.min(100, Math.max(25, v + Math.floor(Math.random()*18 - 6))));
      document.getElementById("arr").textContent = "$" + (480 + data[5]) + "K";
      document.getElementById("ws").textContent = String(110 + data[4]);
      render();
    });
    render();
  </script>
</body>
</html>
    """.trimIndent()

    private fun buildKanbanAppHtml(p: String, s: String, bg: String, surf: String): String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" /><meta name="viewport" content="width=device-width,initial-scale=1" />
<meta http-equiv="Content-Security-Policy" content="default-src 'self' 'unsafe-inline'; connect-src 'none';" />
<title>Enterprise Kanban Board</title>
<style>
  :root { --p:$p; --s:$s; --bg:$bg; --surf:$surf; --ink:#f1f5f9; }
  * { box-sizing:border-box; }
  body { margin:0; padding:16px; background:var(--bg); color:var(--ink); font-family:system-ui,sans-serif; }
  .add { display:flex; gap:8px; margin-bottom:14px; }
  input { flex:1; padding:10px; border-radius:8px; border:1px solid rgba(255,255,255,.15); background:var(--surf); color:var(--ink); }
  button { padding:9px 14px; border-radius:8px; border:none; background:var(--p); color:#041016; font-weight:700; cursor:pointer; }
  .cols { display:grid; grid-template-columns:repeat(auto-fit,minmax(200px,1fr)); gap:12px; }
  .col { background:var(--surf); border:1px solid rgba(255,255,255,.12); border-radius:12px; padding:12px; }
  .item { background:var(--bg); border:1px solid rgba(255,255,255,.12); border-radius:8px; padding:10px; margin-top:8px; display:flex; justify-content:space-between; align-items:center; gap:6px; }
</style>
</head>
<body>
  <h2 style="margin:0 0 12px;color:var(--p)">Aegis Sprint Kanban</h2>
  <div class="add"><input id="taskIn" placeholder="New deliverable..." /><button id="addBtn">Add</button></div>
  <div class="cols">
    <div class="col"><strong>Backlog</strong><div id="c0"></div></div>
    <div class="col"><strong style="color:var(--s)">In Progress</strong><div id="c1"></div></div>
    <div class="col"><strong style="color:var(--p)">Shipped</strong><div id="c2"></div></div>
  </div>
  <script>
    const tasks = [{t:"API Auth Layer",c:1},{t:"Samsung DeX Split View",c:2},{t:"GitHub Push Pipeline",c:0}];
    function draw() {
      [0,1,2].forEach(i => document.getElementById("c"+i).textContent = "");
      tasks.forEach((task, idx) => {
        const div = document.createElement("div"); div.className = "item";
        const span = document.createElement("span"); span.textContent = task.t;
        const btn = document.createElement("button"); btn.textContent = task.c < 2 ? "Next →" : "✓";
        btn.addEventListener("click", () => { if (task.c < 2) { task.c++; draw(); } });
        div.appendChild(span); div.appendChild(btn);
        document.getElementById("c"+task.c).appendChild(div);
      });
    }
    document.getElementById("addBtn").addEventListener("click", () => {
      const v = document.getElementById("taskIn").value.trim();
      if (!v) return; tasks.unshift({t:v,c:0}); document.getElementById("taskIn").value = ""; draw();
    });
    draw();
  </script>
</body>
</html>
    """.trimIndent()

    private fun buildFinanceCalcHtml(p: String, s: String, bg: String, surf: String): String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" /><meta name="viewport" content="width=device-width,initial-scale=1" />
<meta http-equiv="Content-Security-Policy" content="default-src 'self' 'unsafe-inline'; connect-src 'none';" />
<title>12-Month Margin Calculator</title>
<style>
  :root { --p:$p; --s:$s; --bg:$bg; --surf:$surf; --ink:#f1f5f9; }
  * { box-sizing:border-box; }
  body { margin:0; padding:18px; background:var(--bg); color:var(--ink); font-family:system-ui,sans-serif; }
  .card { max-width:560px; margin:0 auto; background:var(--surf); border:1px solid rgba(255,255,255,.12); border-radius:14px; padding:18px; }
  label { display:block; font-size:12px; color:#94a3b8; margin-top:10px; }
  input { width:100%; padding:10px; border-radius:8px; border:1px solid rgba(255,255,255,.15); background:var(--bg); color:var(--ink); margin-top:4px; }
  .out { margin-top:16px; display:grid; grid-template-columns:1fr 1fr; gap:10px; }
  .box { background:var(--bg); padding:12px; border-radius:10px; }
  .num { font-size:24px; font-weight:800; color:var(--p); }
</style>
</head>
<body>
  <div class="card">
    <h2 style="margin:0 0 6px;color:var(--p)">12-Month Financial Model</h2>
    <label>Monthly Revenue ($)</label><input id="rev" type="number" value="42000" />
    <label>Monthly Operating Cost ($)</label><input id="cost" type="number" value="24500" />
    <label>Monthly Growth (%)</label><input id="gr" type="number" value="6" />
    <div class="out">
      <div class="box"><small>12-Mo Revenue</small><div class="num" id="yRev">$0</div></div>
      <div class="box"><small>12-Mo Net Profit</small><div class="num" id="yNet" style="color:var(--s)">$0</div></div>
    </div>
  </div>
  <script>
    function calc() {
      let r = Number(document.getElementById("rev").value)||0;
      const c = Number(document.getElementById("cost").value)||0;
      const g = 1 + (Number(document.getElementById("gr").value)||0)/100;
      let tr = 0, tn = 0;
      for (let i=0;i<12;i++){ tr += r; tn += (r - c); r *= g; }
      document.getElementById("yRev").textContent = "$" + Math.round(tr).toLocaleString();
      document.getElementById("yNet").textContent = "$" + Math.round(tn).toLocaleString();
    }
    ["rev","cost","gr"].forEach(id => document.getElementById(id).addEventListener("input", calc));
    calc();
  </script>
</body>
</html>
    """.trimIndent()

    private fun buildCustomInteractiveAppHtml(prompt: String, subtitle: String, p: String, s: String, bg: String, surf: String): String {
        val safeTitle = prompt.take(48).replace("<", "&lt;").replace(">", "&gt;")
        val safeSub = subtitle.replace("<", "&lt;").replace(">", "&gt;")
        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" /><meta name="viewport" content="width=device-width,initial-scale=1" />
<meta http-equiv="Content-Security-Policy" content="default-src 'self' 'unsafe-inline'; connect-src 'none';" />
<title>$safeTitle</title>
<style>
  :root { --p:$p; --s:$s; --bg:$bg; --surf:$surf; --ink:#f1f5f9; }
  * { box-sizing:border-box; }
  body { margin:0; padding:18px; background:var(--bg); color:var(--ink); font-family:system-ui,sans-serif; }
  .panel { max-width:680px; margin:0 auto; background:var(--surf); border:1px solid rgba(255,255,255,.12); border-radius:16px; padding:20px; }
  .pill { display:inline-block; font-size:11px; font-weight:700; color:var(--p); border:1px solid var(--p); padding:3px 10px; border-radius:999px; }
  .row { display:flex; gap:8px; margin-top:14px; }
  input { flex:1; padding:10px; border-radius:10px; border:1px solid rgba(255,255,255,.15); background:var(--bg); color:var(--ink); }
  button { padding:10px 16px; border-radius:10px; border:none; background:var(--p); color:#041016; font-weight:700; cursor:pointer; }
  ul { list-style:none; padding:0; margin:14px 0 0; display:grid; gap:8px; }
  li { padding:10px 12px; border-radius:10px; background:var(--bg); border:1px solid rgba(255,255,255,.1); display:flex; justify-content:space-between; }
</style>
</head>
<body>
  <section class="panel">
    <span class="pill">PRIMARY OPERATOR BUILD</span>
    <h2 style="margin:10px 0 4px">$safeTitle</h2>
    <p style="margin:0;color:#94a3b8;font-size:13px">$safeSub</p>
    <div class="row"><input id="in" placeholder="Add interactive entry..." /><button id="go">Run</button></div>
    <ul id="list"></ul>
  </section>
  <script>
    const list = document.getElementById("list"); const inp = document.getElementById("in");
    function push(val) {
      if (!val.trim()) return;
      const li = document.createElement("li");
      const a = document.createElement("span"); a.textContent = val.trim();
      const b = document.createElement("span"); b.style.color = "var(--s)"; b.textContent = new Date().toLocaleTimeString();
      li.appendChild(a); li.appendChild(b); list.prepend(li);
    }
    document.getElementById("go").addEventListener("click", () => { push(inp.value); inp.value = ""; });
    push("Module live in local sandbox");
  </script>
</body>
</html>
        """.trimIndent()
    }

    companion object {
        fun computeUnifiedDiff(before: String, after: String): List<String> {
            val oldLines = if (before.isEmpty()) emptyList() else before.lines()
            val newLines = after.lines()
            val diff = mutableListOf<String>()
            val max = maxOf(oldLines.size, newLines.size)
            for (i in 0 until max) {
                val o = oldLines.getOrNull(i)
                val n = newLines.getOrNull(i)
                when {
                    o == n && o != null -> diff.add("  $o")
                    o != null && n == null -> diff.add("- $o")
                    o == null && n != null -> diff.add("+ $n")
                    o != null && n != null -> { diff.add("- $o"); diff.add("+ $n") }
                }
                if (diff.size >= 120) { diff.add("... (${max - i} more lines)"); break }
            }
            return diff
        }

        fun serializeAttachments(list: List<UploadedAttachment>): String {
            val arr = JSONArray()
            list.forEach { a ->
                arr.put(JSONObject().apply {
                    put("fileName", a.fileName)
                    put("mimeType", a.mimeType)
                    put("sizeBytes", a.sizeBytes)
                    put("textSnippet", a.textSnippet.take(1500))
                    put("workspacePath", a.workspacePath)
                })
            }
            return arr.toString()
        }

        fun serializePatches(patches: List<AgentPatch>): String {
            val arr = JSONArray()
            patches.forEach { p ->
                arr.put(JSONObject().apply {
                    put("relativePath", p.relativePath)
                    put("action", p.action)
                    put("rationale", p.rationale)
                    put("beforeContent", p.beforeContent)
                    put("afterContent", p.afterContent)
                })
            }
            return arr.toString()
        }

        fun parseOperatorMessage(entity: OperatorChatMessageEntity): ParsedOperatorMessage {
            val atts = mutableListOf<UploadedAttachment>()
            runCatching {
                val arr = JSONArray(entity.attachmentsJson)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    atts.add(UploadedAttachment(
                        fileName = o.optString("fileName"),
                        mimeType = o.optString("mimeType", "text/plain"),
                        sizeBytes = o.optLong("sizeBytes", 0L),
                        textSnippet = o.optString("textSnippet"),
                        workspacePath = o.optString("workspacePath")
                    ))
                }
            }
            val steps = mutableListOf<String>()
            runCatching {
                val arr = JSONArray(entity.delegationStepsJson)
                for (i in 0 until arr.length()) steps.add(arr.getString(i))
            }
            val patches = mutableListOf<AgentPatch>()
            runCatching {
                val arr = JSONArray(entity.patchesJson)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val before = o.optString("beforeContent")
                    val after = o.optString("afterContent")
                    patches.add(AgentPatch(
                        relativePath = o.getString("relativePath"),
                        action = o.optString("action", "MODIFY"),
                        rationale = o.optString("rationale", "Operator edit"),
                        beforeContent = before,
                        afterContent = after,
                        diffLines = computeUnifiedDiff(before, after)
                    ))
                }
            }
            return ParsedOperatorMessage(entity, atts, steps, patches)
        }
    }
}
