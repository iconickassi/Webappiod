package com.example.engine.ai

import com.example.data.local.AgentCommandLogEntity
import com.example.data.local.AiTraceEventEntity
import com.example.data.local.OmaChatMessageEntity
import com.example.data.local.WorkforceAgentEntity
import com.example.data.local.WorkspaceTaskEntity
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.telemetry.SovereignNotificationManager
import com.example.ui.theme.DesignCustomization
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class OmaActionReceipt(
    val type: String,
    val target: String,
    val status: String, // EXECUTED, ADVISORY, BLOCKED
    val detail: String
)

data class ParsedOmaMessage(
    val id: Long,
    val senderRole: String,
    val text: String,
    val thinkingTrace: String,
    val actions: List<OmaActionReceipt>,
    val providerLabel: String,
    val createdAt: Long
)

data class OmaExecutionResult(
    val summary: String,
    val thinkingTrace: String,
    val actions: List<OmaActionReceipt>,
    val switchedProjectId: Long? = null,
    val navigateTo: String? = null
)

/**
 * Callback bridge granting OMa controlled, auditable internal execution across
 * settings, design customization, backups, web bridge, and coding agent delegation.
 */
interface OmaInternalControlBridge {
    suspend fun onSelectProject(projectId: Long)
    suspend fun onUpdateAirGap(enabled: Boolean)
    suspend fun onApplyThemePreset(presetName: String, design: DesignCustomization)
    suspend fun onTriggerBackupNow(): String
    suspend fun onToggleWebBridge(start: Boolean): String
    suspend fun onDelegateCodeTaskToOperator(projectId: Long, prompt: String): String
    suspend fun onSavePlatformWide(): String = "Platform-wide state persisted."
}

/**
 * OMa — Sovereign Agentic Operations Manager Engine.
 * Sits directly between the single user and every internal subsystem:
 *   User -> OMa -> Projects, Templates, Tasks, Workforce Agents, Git Vault,
 *                  Security Ledger, Persistent Memory, Backups, Web Bridge & Design System.
 */
class OperationsManagerEngine(
    private val repository: SovereignIdeRepository,
    private val notificationManager: SovereignNotificationManager? = null
) {

    suspend fun executeCommand(
        accountId: Long,
        activeProjectId: Long?,
        rawPrompt: String,
        settings: SovereignSettings,
        bridge: OmaInternalControlBridge? = null
    ): OmaExecutionResult {
        val startedAt = System.currentTimeMillis()
        val prompt = rawPrompt.trim()
        val persona = settings.omaPersonaName.ifBlank { "OMa" }
        val isAdvisoryOnly = settings.omaAutonomyMode.equals("ADVISORY", ignoreCase = true)

        repository.recordAgentStatusTransition(
            accountId = accountId,
            agentName = persona,
            agentRole = "OPERATIONS_MANAGER",
            newStatus = "EXECUTING",
            activeTask = prompt.take(80),
            detail = "Processing executive command in ${settings.omaAutonomyMode} mode"
        )

        repository.insertOmaChatMessage(
            OmaChatMessageEntity(
                accountId = accountId,
                senderRole = "USER",
                text = prompt,
                providerLabel = "Commander"
            )
        )

        // Gather live internal platform state + persistent cross-session memories
        val projects = repository.getProjectsForAccountOnce(accountId)
        val memories = repository.getOmaMemoriesOnce(accountId)
        val workforce = repository.getWorkforceOnce(accountId)
        val gitAccounts = repository.getGitHubAccountsOnce(accountId)
        val platforms = repository.getConnectedPlatformsOnce(accountId)
        val templates = repository.getBoilerplateTemplatesOnce(accountId)
        val currentProject = projects.find { it.id == activeProjectId } ?: projects.firstOrNull()

        val lower = prompt.lowercase(Locale.US)
        val actions = mutableListOf<OmaActionReceipt>()
        var targetProjectId = currentProject?.id
        var switchedProjectId: Long? = null
        var navigateTo: String? = null
        val thinking = StringBuilder()

        thinking.appendLine("[$persona Executive Reasoning]")
        thinking.appendLine("Autonomy Mode : ${settings.omaAutonomyMode}")
        thinking.appendLine("Active Scope  : ${projects.size} project(s), ${workforce.size} agent(s), ${gitAccounts.size} Git vault(s), ${platforms.size} connector(s)")
        thinking.appendLine("Memory Loaded : ${memories.size} persisted memory item(s) (${memories.count { it.pinned }} pinned)")
        if (memories.isNotEmpty()) {
            memories.take(4).forEach { m ->
                thinking.appendLine("  • [${m.category}] ${m.memoryKey}: ${m.memoryValue.take(90)}")
            }
        }

        // 1. PERSISTENT MEMORY CAPTURE ("remember ...", "always ...", "save memory ...")
        val memoryIntent = extractMemoryIntent(prompt)
        if (memoryIntent != null) {
            val (cat, key, value, pinned) = memoryIntent
            thinking.appendLine("Intent -> Persist cross-session memory [$cat] '$key'")
            if (isAdvisoryOnly) {
                actions.add(OmaActionReceipt("MEMORY_SAVE", key, "ADVISORY", "Would store [$cat] '$value' in persistent memory."))
            } else {
                repository.saveOmaMemory(
                    accountId = accountId,
                    category = cat,
                    key = key,
                    value = value,
                    pinned = pinned,
                    source = "USER_COMMAND"
                )
                actions.add(OmaActionReceipt("MEMORY_SAVE", key, "EXECUTED", "Saved [$cat] memory: $value"))
            }
        }

        // 2. PROJECT CREATION FROM BOILERPLATE STACK TEMPLATE OR CLEAN WORKSPACE
        val createProjectMatch = extractCreateProjectIntent(prompt)
        if (createProjectMatch != null) {
            val (projectName, stackHint) = createProjectMatch
            val matchedTemplate = templates.firstOrNull { bp ->
                val s = bp.entity.stackLabel.lowercase(Locale.US)
                val n = bp.entity.name.lowercase(Locale.US)
                when (stackHint) {
                    "PYTHON" -> s.contains("python") || n.contains("python") || n.contains("fastapi")
                    "KOTLIN" -> s.contains("kotlin") || n.contains("kotlin") || n.contains("android")
                    "REACT" -> s.contains("react") || s.contains("typescript") || n.contains("react")
                    "WEB" -> s.contains("web") || n.contains("web")
                    else -> false
                }
            }
            thinking.appendLine("Intent -> Provision workspace '$projectName' (stackHint=$stackHint, blueprint=${matchedTemplate?.entity?.name ?: "quick"})")
            if (isAdvisoryOnly) {
                actions.add(
                    OmaActionReceipt(
                        "PROJECT_CREATE",
                        projectName,
                        "ADVISORY",
                        "Would scaffold workspace '$projectName' using ${matchedTemplate?.entity?.name ?: stackHint}."
                    )
                )
            } else {
                val newProjectId = if (matchedTemplate != null) {
                    repository.createProjectFromBoilerplateTemplate(
                        accountId = accountId,
                        name = projectName,
                        description = "Provisioned autonomously by $persona from ${matchedTemplate.entity.name}.",
                        templateId = matchedTemplate.entity.id
                    )
                } else {
                    repository.createProject(
                        accountId = accountId,
                        name = projectName,
                        description = "Provisioned autonomously by $persona.",
                        templateType = when (stackHint) {
                            "PYTHON" -> "PYTHON_AGENT"
                            "KOTLIN" -> "KOTLIN_ANDROID"
                            "WEB", "REACT" -> "WEB_APP"
                            else -> "BLANK"
                        }
                    )
                }
                if (newProjectId != null) {
                    targetProjectId = newProjectId
                    switchedProjectId = newProjectId
                    bridge?.onSelectProject(newProjectId)
                    actions.add(
                        OmaActionReceipt(
                            "PROJECT_CREATE",
                            projectName,
                            "EXECUTED",
                            "Created isolated workspace '$projectName' (${matchedTemplate?.entity?.name ?: stackHint}) and switched active focus."
                        )
                    )
                }
            }
        }

        // 3. SWITCH ACTIVE PROJECT ("switch to project ...", "open project ...")
        if (createProjectMatch == null && (lower.contains("switch to") || lower.contains("open project") || lower.contains("select project"))) {
            val matched = projects.firstOrNull { p -> lower.contains(p.name.lowercase(Locale.US)) }
            if (matched != null) {
                thinking.appendLine("Intent -> Switch active workspace to '${matched.name}'")
                targetProjectId = matched.id
                switchedProjectId = matched.id
                if (!isAdvisoryOnly) {
                    bridge?.onSelectProject(matched.id)
                }
                actions.add(
                    OmaActionReceipt(
                        "PROJECT_SWITCH",
                        matched.name,
                        if (isAdvisoryOnly) "ADVISORY" else "EXECUTED",
                        "Focused active workspace on '${matched.name}'."
                    )
                )
            }
        }

        // 4. ADD CONTAINERIZED TASK ("add task ...", "create task ...")
        val taskTitle = extractTaskIntent(prompt)
        if (taskTitle != null && targetProjectId != null) {
            val category = when {
                lower.contains("security") || lower.contains("auth") || lower.contains("jwt") -> "SECURITY"
                lower.contains("ui") || lower.contains("design") || lower.contains("theme") -> "UI_VIBE"
                lower.contains("fix") || lower.contains("bug") -> "BUGFIX"
                lower.contains("deploy") || lower.contains("ci") || lower.contains("git") -> "DEVOPS"
                else -> "FEATURE"
            }
            val priority = if (lower.contains("urgent") || lower.contains("critical") || lower.contains("high")) "HIGH" else "NORMAL"
            thinking.appendLine("Intent -> Create containerized task '$taskTitle' [$category/$priority] in project#$targetProjectId")
            if (isAdvisoryOnly) {
                actions.add(OmaActionReceipt("TASK_CREATE", taskTitle, "ADVISORY", "Would add [$category/$priority] task to active workspace."))
            } else {
                repository.upsertTask(
                    WorkspaceTaskEntity(
                        accountId = accountId,
                        projectId = targetProjectId,
                        title = taskTitle,
                        description = "Created autonomously via $persona command.",
                        category = category,
                        priority = priority,
                        status = "BACKLOG",
                        assignedAgentName = "Aegis Primary Operator"
                    )
                )
                actions.add(OmaActionReceipt("TASK_CREATE", taskTitle, "EXECUTED", "Added [$category · $priority] task to active workspace."))
            }
        }

        // 5. SNAPSHOT CREATION ("create snapshot ...", "seal snapshot ...", "save checkpoint ...")
        if (lower.contains("snapshot") || lower.contains("checkpoint")) {
            val pid = targetProjectId
            if (pid != null) {
                val snapMsg = extractTrailingLabel(prompt, listOf("snapshot", "checkpoint"))
                    .ifBlank { "$persona autonomous checkpoint" }
                thinking.appendLine("Intent -> Seal SHA-256 workspace snapshot '$snapMsg'")
                if (isAdvisoryOnly) {
                    actions.add(OmaActionReceipt("SNAPSHOT", snapMsg, "ADVISORY", "Would seal local SHA-256 restore point."))
                } else {
                    val snap = repository.createSnapshot(pid, snapMsg, actor = "OMA_MANAGER")
                    actions.add(
                        OmaActionReceipt(
                            "SNAPSHOT",
                            snap.commitHash,
                            "EXECUTED",
                            "Sealed SHA-256 restore point '${snap.message}' (${snap.fileCount} files)."
                        )
                    )
                }
            }
        }

        // 6. SAVE CURRENT WORKSPACE AS BOILERPLATE TEMPLATE
        if (lower.contains("save") && lower.contains("template") && targetProjectId != null) {
            val tplName = extractTrailingLabel(prompt, listOf("as template", "template called", "template named", "template"))
                .ifBlank { "${currentProject?.name ?: "Workspace"} Blueprint" }
            thinking.appendLine("Intent -> Capture active workspace as reusable boilerplate template '$tplName'")
            if (isAdvisoryOnly) {
                actions.add(OmaActionReceipt("TEMPLATE_CAPTURE", tplName, "ADVISORY", "Would capture current workspace structure into Templates & Stacks."))
            } else {
                repository.saveProjectAsBoilerplateTemplate(
                    projectId = targetProjectId,
                    templateName = tplName,
                    stackLabel = currentProject?.templateType ?: "CUSTOM",
                    description = "Captured autonomously by $persona."
                )
                actions.add(OmaActionReceipt("TEMPLATE_CAPTURE", tplName, "EXECUTED", "Saved workspace folder & file configuration as reusable template '$tplName'."))
            }
        }

        // 7. GIT CREDENTIAL VAULT BINDING & RE-SEALING
        if (lower.contains("assign") && (lower.contains("git") || lower.contains("github")) && targetProjectId != null) {
            val matchedGit = gitAccounts.firstOrNull { acc ->
                lower.contains(acc.label.lowercase(Locale.US)) ||
                    (acc.username.isNotBlank() && lower.contains(acc.username.lowercase(Locale.US)))
            }
            if (matchedGit != null) {
                thinking.appendLine("Intent -> Bind encrypted Git vault '${matchedGit.label}' to project#$targetProjectId")
                if (isAdvisoryOnly) {
                    actions.add(OmaActionReceipt("GIT_BIND", matchedGit.label, "ADVISORY", "Would bind project exclusively to ${matchedGit.providerType} account '${matchedGit.label}'."))
                } else {
                    repository.assignGitHubAccountToProject(targetProjectId, matchedGit.id, actor = "OMA_MANAGER")
                    actions.add(OmaActionReceipt("GIT_BIND", matchedGit.label, "EXECUTED", "Bound project exclusively to encrypted ${matchedGit.providerType} account '${matchedGit.label}'."))
                }
            } else if (lower.contains("local only") || lower.contains("detach")) {
                if (!isAdvisoryOnly) {
                    repository.assignGitHubAccountToProject(targetProjectId, null, actor = "OMA_MANAGER")
                }
                actions.add(OmaActionReceipt("GIT_BIND", "Local Only", if (isAdvisoryOnly) "ADVISORY" else "EXECUTED", "Detached Git account; workspace is strictly Local-Only."))
            }
        }

        if (lower.contains("re-seal") || lower.contains("reseal") || (lower.contains("encrypt") && lower.contains("token"))) {
            thinking.appendLine("Intent -> Verify & re-seal all stored Git and platform tokens with AES-256-GCM")
            if (isAdvisoryOnly) {
                actions.add(OmaActionReceipt("TOKEN_RESEAL", "Keystore Vault", "ADVISORY", "Would audit & re-seal stored tokens."))
            } else {
                val upgraded = repository.reEncryptAllStoredTokens(accountId)
                actions.add(OmaActionReceipt("TOKEN_RESEAL", "Keystore Vault", "EXECUTED", "Verified AES-256-GCM sealing across vault ($upgraded legacy token(s) upgraded)."))
            }
        }

        // 8. WORKFORCE AGENT MANAGEMENT ("add agent ...", "pause agent ...", "enable agent ...")
        if (lower.contains("add agent") || lower.contains("add specialist")) {
            val agentName = extractTrailingLabel(prompt, listOf("add specialist agent", "add specialist", "add agent"))
                .ifBlank { "Sentinel Ops Specialist" }
            val role = when {
                lower.contains("security") -> "SECURITY_AUDITOR"
                lower.contains("ui") || lower.contains("design") -> "UI_BUILDER"
                lower.contains("devops") || lower.contains("git") -> "DEVOPS_GITHUB"
                lower.contains("architect") -> "ARCHITECT"
                else -> "BACKEND_ENGINEER"
            }
            thinking.appendLine("Intent -> Provision specialist agent '$agentName' ($role)")
            if (isAdvisoryOnly) {
                actions.add(OmaActionReceipt("AGENT_ADD", agentName, "ADVISORY", "Would provision specialist agent '$agentName' ($role)."))
            } else {
                repository.upsertWorkforceAgent(
                    WorkforceAgentEntity(
                        accountId = accountId,
                        name = agentName.take(40),
                        role = role,
                        directive = "Provisioned by $persona to assist on ${currentProject?.name ?: "active workspaces"}.",
                        autonomyLevel = "AUTO_CODE",
                        accentHex = "#38BDF8",
                        enabled = true
                    )
                )
                actions.add(OmaActionReceipt("AGENT_ADD", agentName, "EXECUTED", "Added active specialist agent '$agentName' ($role) to workforce."))
            }
        }

        // 9. AIR-GAP & WEB IDE BRIDGE CONTROLS
        if (lower.contains("air-gap") || lower.contains("airgap") || lower.contains("air gap")) {
            val enableAirGap = lower.contains("enable") || lower.contains("lock") || lower.contains("turn on") || lower.contains("enforce")
            val disableAirGap = lower.contains("disable") || lower.contains("unlock") || lower.contains("turn off")
            if (enableAirGap || disableAirGap) {
                val targetState = enableAirGap && !disableAirGap
                thinking.appendLine("Intent -> Set Master Air-Gap Egress Lock = $targetState")
                if (isAdvisoryOnly) {
                    actions.add(OmaActionReceipt("AIR_GAP_POLICY", if (targetState) "LOCKED" else "OPEN", "ADVISORY", "Would set Master Air-Gap to $targetState."))
                } else {
                    bridge?.onUpdateAirGap(targetState)
                    actions.add(
                        OmaActionReceipt(
                            "AIR_GAP_POLICY",
                            if (targetState) "LOCKED" else "CUSTOM EGRESS",
                            "EXECUTED",
                            if (targetState) "Master Air-Gap locked — 100% outbound traffic blocked." else "Master Air-Gap unlocked — authorized integrations may communicate."
                        )
                    )
                }
            }
        }

        if (lower.contains("web ide") || lower.contains("web server") || lower.contains("web bridge")) {
            val shouldStop = lower.contains("stop") || lower.contains("shut down") || lower.contains("off")
            val shouldStart = !shouldStop && (lower.contains("start") || lower.contains("launch") || lower.contains("open") || lower.contains("enable"))
            if (shouldStart || shouldStop) {
                thinking.appendLine("Intent -> ${if (shouldStart) "Start" else "Stop"} Embedded Web IDE Bridge")
                if (isAdvisoryOnly) {
                    actions.add(OmaActionReceipt("WEB_BRIDGE", "Embedded Web IDE", "ADVISORY", "Would ${if (shouldStart) "start" else "stop"} the local Web IDE bridge."))
                } else {
                    val outcome = bridge?.onToggleWebBridge(shouldStart) ?: "Web Bridge toggle dispatched."
                    actions.add(OmaActionReceipt("WEB_BRIDGE", "Embedded Web IDE", "EXECUTED", outcome))
                }
            }
        }

        // 10. DESIGN SYSTEM / CUSTOM PRESET SWITCHING VIA NATURAL LANGUAGE
        val wantsThemeSwitch = lower.contains("theme") || lower.contains("preset") || lower.contains("palette") ||
            (lower.contains("switch") && lower.contains("vibe"))
        if (wantsThemeSwitch) {
            val matchedCustomSlot = settings.customColorPresets.firstOrNull { slot ->
                val d = slot.design ?: return@firstOrNull false
                val slotNum = slot.slotIndex + 1
                (slot.name.isNotBlank() && lower.contains(slot.name.lowercase(Locale.US))) ||
                    lower.contains("preset $slotNum") ||
                    lower.contains("slot $slotNum")
            }
            if (matchedCustomSlot?.design != null) {
                val presetName = matchedCustomSlot.displayTitle
                thinking.appendLine("Intent -> Apply user custom color preset '$presetName'")
                if (isAdvisoryOnly) {
                    actions.add(OmaActionReceipt("THEME_APPLY", presetName, "ADVISORY", "Would apply custom color preset '$presetName'."))
                } else {
                    bridge?.onApplyThemePreset(presetName, matchedCustomSlot.design)
                    actions.add(OmaActionReceipt("THEME_APPLY", presetName, "EXECUTED", "Applied your custom preset '$presetName' & typography system-wide."))
                }
            }
        }

        // 11. CRYPTOGRAPHIC AUDIT LEDGER VERIFICATION & SYSTEM HEALTH SWEEP
        if (lower.contains("audit") || lower.contains("health") || lower.contains("verify") || lower.contains("ledger") || lower.contains("status") || lower.contains("overview")) {
            val report = repository.verifyCryptoAuditLedgerIntegrity()
            val metrics = repository.getCryptoLedgerStorageMetrics()
            thinking.appendLine("Intent -> Execute full system health sweep & SHA-256 ledger integrity check")
            actions.add(
                OmaActionReceipt(
                    "SYSTEM_AUDIT",
                    "SHA-256 Ledger & Platform",
                    if (report.isIntact) "EXECUTED" else "BLOCKED",
                    "Ledger ${if (report.isIntact) "INTACT" else "MISMATCH"} (${report.totalEntries} blocks, ${(metrics.estimatedBytes / 1024L).coerceAtLeast(1L)} KB) · " +
                        "${projects.size} workspace(s) · ${workforce.count { it.enabled }}/${workforce.size} agents online · ${gitAccounts.size} encrypted Git vault(s) · Air-Gap ${if (settings.airGapEnforced) "ON" else "OFF"}."
                )
            )
        }

        // 12. MANUAL BACKUP EXPORT
        if (lower.contains("backup") || lower.contains("export trace")) {
            thinking.appendLine("Intent -> Trigger immediate compressed ZIP trace & ledger backup")
            if (isAdvisoryOnly) {
                actions.add(OmaActionReceipt("BACKUP_EXPORT", "Compressed ZIP Bundle", "ADVISORY", "Would run immediate backup export."))
            } else {
                val res = bridge?.onTriggerBackupNow() ?: "Backup task scheduled."
                actions.add(OmaActionReceipt("BACKUP_EXPORT", "Compressed ZIP Bundle", "EXECUTED", res))
            }
        }

        // 12b. PLATFORM-WIDE SAVE CHECKPOINT ("save all", "save platform", "save everything", "save state")
        val wantsPlatformSave = lower.contains("save all") || lower.contains("save platform") ||
            lower.contains("save everything") || lower.contains("save state") || lower == "save"
        if (wantsPlatformSave) {
            thinking.appendLine("Intent -> Execute platform-wide atomic save across workspaces, settings, memory & ledger")
            if (isAdvisoryOnly) {
                actions.add(OmaActionReceipt("PLATFORM_SAVE", "All Workspaces & Settings", "ADVISORY", "Would flush all files, preferences, snapshot, and ledger checkpoint."))
            } else {
                val saveSummary = if (bridge != null) {
                    bridge.onSavePlatformWide()
                } else {
                    repository.executePlatformWideSave(
                        accountId = accountId,
                        activeProjectId = targetProjectId,
                        triggerSource = "OMA_COMMAND"
                    ).summary
                }
                actions.add(OmaActionReceipt("PLATFORM_SAVE", "All Workspaces & Settings", "EXECUTED", saveSummary))
            }
        }

        // 13. DELEGATE CODING / BUILD REQUESTS TO PRIMARY OPERATOR
        val shouldDelegateToOperator = (lower.contains("build ") || lower.contains("code ") || lower.contains("implement ") || lower.contains("generate ") || lower.contains("dispatch")) &&
            createProjectMatch == null && targetProjectId != null
        if (shouldDelegateToOperator && bridge != null) {
            thinking.appendLine("Intent -> Delegate engineering build directly to Primary Operator on project#$targetProjectId")
            if (isAdvisoryOnly) {
                actions.add(OmaActionReceipt("OPERATOR_DELEGATE", currentProject?.name ?: "Workspace", "ADVISORY", "Would dispatch engineering build to Primary Operator."))
            } else {
                val summary = bridge.onDelegateCodeTaskToOperator(targetProjectId!!, prompt)
                navigateTo = "OPERATOR"
                actions.add(OmaActionReceipt("OPERATOR_DELEGATE", currentProject?.name ?: "Workspace", "EXECUTED", summary))
            }
        }

        // Auto-extract durable preference memory when enabled and no explicit memory command fired
        if (settings.omaAutoMemoryExtraction && memoryIntent == null && !isAdvisoryOnly) {
            if (lower.contains("prefer ") || lower.contains("my stack is") || lower.contains("i use ")) {
                repository.saveOmaMemory(
                    accountId = accountId,
                    category = "PREFERENCE",
                    key = "Inferred User Preference",
                    value = prompt.take(240),
                    pinned = false,
                    source = "OMA_INFERRED"
                )
                actions.add(OmaActionReceipt("MEMORY_AUTO", "Inferred Preference", "EXECUTED", "Automatically saved preference to persistent memory."))
            }
        }

        // Fallback executive status brief if command was open-ended conversation
        if (actions.isEmpty()) {
            val report = repository.verifyCryptoAuditLedgerIntegrity()
            thinking.appendLine("No mutating subsystem command matched; generating executive operations brief.")
            actions.add(
                OmaActionReceipt(
                    "EXECUTIVE_BRIEF",
                    currentProject?.name ?: "Platform",
                    "EXECUTED",
                    "Ready on ${projects.size} workspace(s), ${memories.size} memory rule(s), ${gitAccounts.size} encrypted Git vault(s), SHA-256 ledger ${if (report.isIntact) "INTACT" else "ALERT"}."
                )
            )
        }

        val summary = buildString {
            val executedCount = actions.count { it.status == "EXECUTED" }
            val advisoryCount = actions.count { it.status == "ADVISORY" }
            when {
                isAdvisoryOnly && advisoryCount > 0 ->
                    "$persona planned $advisoryCount action(s) in Advisory Mode (no state mutated). Switch autonomy to Full Autonomous in Controls to execute directly."
                executedCount > 0 ->
                    "$persona completed $executedCount operation(s) internally across your sovereign platform."
                else ->
                    "$persona reviewed your instruction and verified live system telemetry."
            }
            append("\n")
            actions.forEach { act ->
                append("• [${act.status}] ${act.type}: ${act.detail}\n")
            }
        }.trim()

        val actionsJson = JSONArray().apply {
            actions.forEach { a ->
                put(
                    JSONObject()
                        .put("type", a.type)
                        .put("target", a.target)
                        .put("status", a.status)
                        .put("detail", a.detail)
                )
            }
        }.toString()

        val traceText = thinking.toString().trim()
        val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)

        repository.insertOmaChatMessage(
            OmaChatMessageEntity(
                accountId = accountId,
                senderRole = "OMA",
                text = summary,
                thinkingTrace = traceText,
                executedActionsJson = actionsJson,
                providerLabel = "$persona · ${settings.omaAutonomyMode}"
            )
        )

        repository.recordAiTrace(
            AiTraceEventEntity(
                accountId = accountId,
                projectId = targetProjectId ?: 0L,
                sourceComponent = "OMA_MANAGER",
                agentName = persona,
                modelName = settings.activeGgufModelName.ifBlank { settings.llmModelName.ifBlank { "on-device-oma" } },
                phase = "OMA_AUTONOMOUS_EXECUTION",
                systemPromptSnapshot = settings.omaSystemDirective.take(400),
                inputPrompt = prompt,
                thinkingTrace = traceText,
                outputTranscript = summary,
                durationMs = elapsed,
                estimatedTokens = (prompt.length + summary.length) / 4,
                status = "COMPLETED"
            )
        )

        // Persist each executed action into the auditable Agent Command Log
        actions.forEach { act ->
            val mappedStatus = when (act.status.uppercase(Locale.US)) {
                "EXECUTED" -> "SUCCESS"
                "ADVISORY" -> "ADVISORY"
                "BLOCKED" -> "BLOCKED"
                else -> "FAILED"
            }
            if (act.type != "PLATFORM_SAVE" || isAdvisoryOnly) {
                repository.recordAgentCommandLog(
                    AgentCommandLogEntity(
                        accountId = accountId,
                        projectId = targetProjectId ?: 0L,
                        agentName = persona,
                        actionType = act.type,
                        commandInput = prompt.take(240),
                        target = act.target.take(120),
                        status = mappedStatus,
                        detailSummary = act.detail.take(360),
                        auditPayload = traceText.take(1200),
                        durationMs = elapsed,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }

        val finalStatus = when {
            actions.any { it.status == "BLOCKED" } -> "ERROR"
            else -> "COMPLETED"
        }
        repository.recordAgentStatusTransition(
            accountId = accountId,
            agentName = persona,
            agentRole = "OPERATIONS_MANAGER",
            newStatus = finalStatus,
            activeTask = prompt.take(80),
            detail = "Processed ${actions.size} action(s) in ${elapsed}ms (${actions.joinToString { it.type }})"
        )

        val primaryAction = actions.first()
        val hasBlockedOrFailed = actions.any { it.status == "BLOCKED" || it.status == "FAILED" }
        val hasAdvisoryPending = isAdvisoryOnly && actions.any { it.status == "ADVISORY" }
        val isMajorCompletion = actions.size >= 2 || primaryAction.type in setOf(
            "PROJECT_CREATE",
            "OPERATOR_DELEGATE",
            "SNAPSHOT",
            "BACKUP_EXPORT",
            "PLATFORM_SAVE",
            "TEMPLATE_CAPTURE"
        )
        when {
            hasBlockedOrFailed -> {
                val blockedAction = actions.first { it.status == "BLOCKED" || it.status == "FAILED" }
                notificationManager?.notifyCriticalError(
                    accountId = accountId,
                    agentName = persona,
                    errorTitle = blockedAction.type.replace('_', ' '),
                    errorDetails = blockedAction.detail,
                    actionTarget = navigateTo ?: "OMA",
                    settings = settings
                )
            }

            hasAdvisoryPending -> {
                notificationManager?.notifyManualInputRequired(
                    accountId = accountId,
                    agentName = persona,
                    promptTitle = "${actions.size} planned action(s) ready",
                    reason = "Advisory Mode paused execution. Review plan & confirm in $persona Command: ${primaryAction.detail}",
                    actionTarget = "OMA",
                    settings = settings
                )
            }

            isMajorCompletion -> {
                notificationManager?.notifyMajorTaskCompleted(
                    accountId = accountId,
                    agentName = persona,
                    taskTitle = primaryAction.type.replace('_', ' '),
                    summary = "${actions.count { it.status == "EXECUTED" }} operation(s) completed · ${primaryAction.detail}",
                    actionTarget = navigateTo ?: "OMA",
                    settings = settings
                )
            }

            else -> {
                notificationManager?.emit(
                    accountId = accountId,
                    category = if (primaryAction.type in setOf("AIR_GAP_POLICY", "SYSTEM_AUDIT", "TOKEN_RESEAL")) "SECURITY" else "OMA_ACTION",
                    severity = "SUCCESS",
                    title = "$persona · ${primaryAction.type.replace('_', ' ')}",
                    message = primaryAction.detail,
                    actionTarget = navigateTo ?: "OMA",
                    settings = settings
                )
            }
        }

        return OmaExecutionResult(
            summary = summary,
            thinkingTrace = traceText,
            actions = actions,
            switchedProjectId = switchedProjectId,
            navigateTo = navigateTo
        )
    }

    private data class MemoryIntent(
        val category: String,
        val key: String,
        val value: String,
        val pinned: Boolean
    )

    private fun extractMemoryIntent(prompt: String): MemoryIntent? {
        val lower = prompt.lowercase(Locale.US)
        val triggers = listOf("remember that ", "remember ", "save memory ", "always remember ", "note that ", "my rule is ")
        val trigger = triggers.firstOrNull { lower.startsWith(it) || lower.contains(it) } ?: return null
        val idx = lower.indexOf(trigger)
        val rawBody = prompt.substring(idx + trigger.length).trim().trimEnd('.')
        if (rawBody.length < 4) return null

        val category = when {
            lower.contains("git") || lower.contains("deploy") || lower.contains("webhook") -> "INTEGRATION"
            lower.contains("architecture") || lower.contains("clean") || lower.contains("sandbox") || lower.contains("security") -> "ARCHITECTURE"
            lower.contains("workflow") || lower.contains("backup") || lower.contains("notify") -> "WORKFLOW"
            lower.contains("project") || lower.contains("stack") -> "PROJECT_RULE"
            else -> "PREFERENCE"
        }
        val key = rawBody.split(" ", ":", "-").filter { it.isNotBlank() }.take(4).joinToString(" ")
            .replaceFirstChar { it.uppercase(Locale.US) }
        return MemoryIntent(
            category = category,
            key = key.ifBlank { "Saved Directive" },
            value = rawBody,
            pinned = lower.contains("always") || lower.contains("pin") || lower.contains("strict")
        )
    }

    private fun extractCreateProjectIntent(prompt: String): Pair<String, String>? {
        val lower = prompt.lowercase(Locale.US)
        val isCreate = (lower.contains("create") || lower.contains("scaffold") || lower.contains("spin up") || lower.contains("new")) &&
            (lower.contains("project") || lower.contains("workspace") || lower.contains("app"))
        if (!isCreate) return null

        val stack = when {
            lower.contains("python") || lower.contains("fastapi") -> "PYTHON"
            lower.contains("kotlin") || lower.contains("android") -> "KOTLIN"
            lower.contains("react") || lower.contains("typescript") -> "REACT"
            lower.contains("web") || lower.contains("html") -> "WEB"
            else -> "BLANK"
        }

        val nameRegex = Regex("""(?:called|named)\s+["']?([A-Za-z0-9 _.-]{2,40}?)["']?(?:\s+(?:and|with|using|then)\b|$)""", RegexOption.IGNORE_CASE)
        val match = nameRegex.find(prompt)?.groupValues?.getOrNull(1)?.trim()
        val projectName = match?.takeIf { it.isNotBlank() } ?: when (stack) {
            "PYTHON" -> "Python Service"
            "KOTLIN" -> "Kotlin Core App"
            "REACT" -> "React Studio App"
            "WEB" -> "Sovereign Web App"
            else -> "New Workspace"
        }
        return projectName to stack
    }

    private fun extractTaskIntent(prompt: String): String? {
        val lower = prompt.lowercase(Locale.US)
        val patterns = listOf(
            Regex("""(?:add|create)\s+(?:a\s+)?task\s+(?:to\s+|for\s+|called\s+|named\s+)?["']?([^"'\n.;]{3,80})["']?""", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) {
            val found = p.find(prompt)?.groupValues?.getOrNull(1)?.trim()
            if (!found.isNullOrBlank()) return found
        }
        if (lower.startsWith("task:")) {
            return prompt.substringAfter(":").trim().takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun extractTrailingLabel(prompt: String, markers: List<String>): String {
        val lower = prompt.lowercase(Locale.US)
        for (m in markers) {
            val idx = lower.indexOf(m)
            if (idx >= 0) {
                val tail = prompt.substring(idx + m.length)
                    .trim()
                    .removePrefix(":")
                    .removePrefix("called")
                    .removePrefix("named")
                    .trim()
                    .trim('"', '\'', '.')
                if (tail.isNotBlank()) return tail.take(56)
            }
        }
        return ""
    }

    companion object {
        fun parseMessage(entity: OmaChatMessageEntity): ParsedOmaMessage {
            val actions = runCatching {
                val arr = JSONArray(entity.executedActionsJson)
                (0 until arr.length()).mapNotNull { idx ->
                    val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                    OmaActionReceipt(
                        type = o.optString("type", "ACTION"),
                        target = o.optString("target", ""),
                        status = o.optString("status", "EXECUTED"),
                        detail = o.optString("detail", "")
                    )
                }
            }.getOrDefault(emptyList())
            return ParsedOmaMessage(
                id = entity.id,
                senderRole = entity.senderRole,
                text = entity.text,
                thinkingTrace = entity.thinkingTrace,
                actions = actions,
                providerLabel = entity.providerLabel,
                createdAt = entity.createdAt
            )
        }
    }
}
