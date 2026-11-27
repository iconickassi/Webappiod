package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.EnterpriseAccountEntity
import com.example.data.local.WorkforceAgentEntity
import com.example.data.local.WorkspaceProjectEntity
import com.example.data.local.WorkspaceTaskEntity
import com.example.data.preferences.LlmProviderType
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.ParsedBoilerplateTemplate
import com.example.engine.ai.AgentPatch
import com.example.engine.ai.DetectedGgufModel
import com.example.engine.ai.ParsedOperatorMessage
import com.example.engine.ai.UploadedAttachment
import com.example.ui.components.DiffPreviewBlock
import com.example.ui.components.NewProjectDialog
import com.example.ui.components.SandboxedWebPreview
import com.example.ui.components.StatusBeaconPill
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald

private enum class OperatorPaneMode { CHAT, TASKS, PREVIEW }

@Composable
fun OperatorScreen(
    accounts: List<EnterpriseAccountEntity>,
    activeAccount: EnterpriseAccountEntity?,
    projects: List<WorkspaceProjectEntity>,
    activeProject: WorkspaceProjectEntity?,
    projectTasks: List<WorkspaceTaskEntity>,
    workforce: List<WorkforceAgentEntity>,
    messages: List<ParsedOperatorMessage>,
    pendingAttachments: List<UploadedAttachment>,
    previewHtml: String,
    previewConsole: List<String>,
    settings: SovereignSettings,
    detectedGgufModels: List<DetectedGgufModel>,
    activeBridgeModel: DetectedGgufModel?,
    isBusy: Boolean,
    onSelectGgufModel: (DetectedGgufModel) -> Unit,
    onToggleGgufAutoSwitch: (Boolean) -> Unit,
    onSelectAccount: (Long) -> Unit,
    onSelectProject: (Long) -> Unit,
    onCreateProject: (String, String, String) -> Unit,
    onCreateContainerizedProject: (String, String, String, String, String, String) -> Unit,
    boilerplateTemplates: List<ParsedBoilerplateTemplate> = emptyList(),
    onCreateProjectFromTemplate: ((String, String, Long, String, String, String) -> Unit)? = null,
    onSelectVibeMode: (String) -> Unit,
    onUpdateProjectContainer: (String, String, String, String) -> Unit,
    onAddTask: (String, String, String, String, String) -> Unit,
    onUpdateTaskStatus: (Long, String) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onRunTaskWithAi: (WorkspaceTaskEntity) -> Unit,
    onLockVaultNow: () -> Unit,
    onPickUploadFiles: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSendCommand: (String) -> Unit,
    onApplyPatches: (Long, List<AgentPatch>) -> Unit,
    onRevertPatches: (Long, List<AgentPatch>) -> Unit,
    onRefreshPreview: () -> Unit,
    onPreviewConsoleLog: (String) -> Unit,
    onOpenInIde: () -> Unit,
    onGenerateHandoff: () -> Unit,
    modifier: Modifier = Modifier
) {
    var prompt by remember { mutableStateOf("") }
    var paneMode by remember { mutableStateOf(OperatorPaneMode.CHAT) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showContainerConfigDialog by remember { mutableStateOf(false) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showModelSwitchMenu by remember { mutableStateOf(false) }
    var previewViewport by remember { mutableStateOf("FULL") } // MOBILE, TABLET, FULL

    val activeAgentCount = workforce.count { it.enabled }
    val primaryOperator = workforce.find { it.role == "PRIMARY_OPERATOR" }?.name ?: "Aegis Operator"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Enterprise Account + Project + Live Preview / Tasks Header
        OperatorTopHeader(
            accounts = accounts,
            activeAccount = activeAccount,
            projects = projects,
            activeProject = activeProject,
            taskCount = projectTasks.count { it.status != "DONE" },
            activeAgentCount = activeAgentCount,
            paneMode = paneMode,
            vaultLockEnabled = settings.vaultLockEnabled && settings.vaultPassphraseHash.isNotBlank(),
            onSelectAccount = onSelectAccount,
            onSelectProject = onSelectProject,
            onNewProject = { showNewProjectDialog = true },
            onSelectPaneMode = { next ->
                if (next == OperatorPaneMode.PREVIEW) onRefreshPreview()
                paneMode = next
            },
            onOpenContainerConfig = { showContainerConfigDialog = true },
            onGenerateHandoff = onGenerateHandoff,
            onLockVaultNow = onLockVaultNow
        )

        // Transparent AI Runtime + Vibe Mode Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val validGgufModels = remember(detectedGgufModels) { detectedGgufModels.filter { it.isValid } }
            val activeModelLabel = activeBridgeModel?.modelSlug
                ?: settings.activeGgufModelName.ifBlank { settings.llmModelName.ifBlank { "On-Device" } }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when {
                        settings.airGapEnforced -> "Air-Gapped Sovereign · Model: $activeModelLabel"
                        settings.llmProvider == LlmProviderType.ON_DEVICE_AUTONOMOUS ->
                            "On-Device Engine · Active GGUF: $activeModelLabel"
                        else -> "Local LLM: $activeModelLabel @ ${settings.llmEndpointUrl}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))

                // Live GGUF Model Switcher Pill for Agent Execution
                Box {
                    Surface(
                        onClick = { showModelSwitchMenu = true },
                        shape = RoundedCornerShape(999.dp),
                        color = if (activeBridgeModel != null) SovereignEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (activeBridgeModel != null) SovereignEmerald.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.testTag("operator_model_switcher_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.Memory,
                                contentDescription = "Switch active GGUF model",
                                tint = if (activeBridgeModel != null) SovereignEmerald else ElectricCyan,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (validGgufModels.isNotEmpty()) "${activeModelLabel.take(12)} (${validGgufModels.size})" else "GGUF",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeBridgeModel != null) SovereignEmerald else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showModelSwitchMenu,
                        onDismissRequest = { showModelSwitchMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        if (settings.ggufAutoSwitchDuringAgent) "Auto-Switch by Task: ON" else "Auto-Switch by Task: OFF",
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (settings.ggufAutoSwitchDuringAgent) SovereignEmerald else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        "Or type @model:<slug> in any command",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = ElectricCyan)
                            },
                            onClick = {
                                onToggleGgufAutoSwitch(!settings.ggufAutoSwitchDuringAgent)
                                showModelSwitchMenu = false
                            }
                        )
                        HorizontalDivider()
                        if (validGgufModels.isEmpty()) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "No verified .gguf in watched folder.\nBind folder in Enterprise > AI Engine.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = { showModelSwitchMenu = false }
                            )
                        } else {
                            validGgufModels.forEach { gm ->
                                val selected = activeBridgeModel?.id == gm.id
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = if (selected) "✓ ${gm.modelSlug}" else gm.modelSlug,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) SovereignEmerald else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                "${gm.architecture.ifBlank { "gguf" }} · ${gm.quantizationTag} · ${gm.recommendedRoles.joinToString()}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        onSelectGgufModel(gm)
                                        showModelSwitchMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))
                StatusBeaconPill(
                    label = "$activeAgentCount AGENTS",
                    accentColor = MaterialTheme.colorScheme.primary
                )
            }

            // Vibe Mode Switcher Row
            val currentVibe = activeProject?.vibeMode ?: "VIBE_BUILDER"
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    "VIBE_BUILDER" to "Vibe Builder",
                    "PRODUCTION_ENGINEER" to "Prod Eng",
                    "ARCHITECT_DEEP" to "Deep Arch",
                    "RAPID_PROTOTYPE" to "Prototype",
                    "SECURITY_HARDEN" to "Harden"
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = currentVibe == id,
                        onClick = { onSelectVibeMode(id) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("vibe_mode_chip_$id")
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Adaptive Samsung Phone vs Samsung DeX / Fold Split View
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isSplitDesktop = maxWidth >= 820.dp

            if (isSplitDesktop) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (paneMode == OperatorPaneMode.TASKS) {
                        OperatorTasksBoard(
                            activeProject = activeProject,
                            tasks = projectTasks,
                            onOpenAddTask = { showAddTaskDialog = true },
                            onUpdateStatus = onUpdateTaskStatus,
                            onDeleteTask = onDeleteTask,
                            onRunWithAi = { task ->
                                onRunTaskWithAi(task)
                                paneMode = OperatorPaneMode.CHAT
                            },
                            modifier = Modifier.weight(1.05f).fillMaxHeight()
                        )
                    } else {
                        OperatorChatColumn(
                            primaryOperatorName = primaryOperator,
                            messages = messages,
                            pendingAttachments = pendingAttachments,
                            prompt = prompt,
                            isBusy = isBusy,
                            onPromptChange = { prompt = it },
                            onPickUploadFiles = onPickUploadFiles,
                            onRemoveAttachment = onRemoveAttachment,
                            onSend = {
                                if (prompt.isNotBlank()) {
                                    onSendCommand(prompt)
                                    prompt = ""
                                }
                            },
                            onApplyPatches = onApplyPatches,
                            onRevertPatches = onRevertPatches,
                            onOpenPreview = onRefreshPreview,
                            onOpenInIde = onOpenInIde,
                            modifier = Modifier.weight(1.05f).fillMaxHeight()
                        )
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LiveV0PreviewStage(
                        previewHtml = previewHtml,
                        previewConsole = previewConsole,
                        viewport = previewViewport,
                        airGapEnforced = settings.airGapEnforced,
                        onSelectViewport = { previewViewport = it },
                        onRefresh = onRefreshPreview,
                        onConsoleLog = onPreviewConsoleLog,
                        onOpenInIde = onOpenInIde,
                        modifier = Modifier.weight(0.95f).fillMaxHeight()
                    )
                }
            } else {
                when (paneMode) {
                    OperatorPaneMode.PREVIEW -> {
                        LiveV0PreviewStage(
                            previewHtml = previewHtml,
                            previewConsole = previewConsole,
                            viewport = previewViewport,
                            airGapEnforced = settings.airGapEnforced,
                            onSelectViewport = { previewViewport = it },
                            onRefresh = onRefreshPreview,
                            onConsoleLog = onPreviewConsoleLog,
                            onOpenInIde = onOpenInIde,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    OperatorPaneMode.TASKS -> {
                        OperatorTasksBoard(
                            activeProject = activeProject,
                            tasks = projectTasks,
                            onOpenAddTask = { showAddTaskDialog = true },
                            onUpdateStatus = onUpdateTaskStatus,
                            onDeleteTask = onDeleteTask,
                            onRunWithAi = { task ->
                                onRunTaskWithAi(task)
                                paneMode = OperatorPaneMode.CHAT
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    OperatorPaneMode.CHAT -> {
                        OperatorChatColumn(
                            primaryOperatorName = primaryOperator,
                            messages = messages,
                            pendingAttachments = pendingAttachments,
                            prompt = prompt,
                            isBusy = isBusy,
                            onPromptChange = { prompt = it },
                            onPickUploadFiles = onPickUploadFiles,
                            onRemoveAttachment = onRemoveAttachment,
                            onSend = {
                                if (prompt.isNotBlank()) {
                                    onSendCommand(prompt)
                                    prompt = ""
                                }
                            },
                            onApplyPatches = onApplyPatches,
                            onRevertPatches = onRevertPatches,
                            onOpenPreview = {
                                onRefreshPreview()
                                paneMode = OperatorPaneMode.PREVIEW
                            },
                            onOpenInIde = onOpenInIde,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    if (showNewProjectDialog) {
        NewProjectDialog(
            onDismiss = { showNewProjectDialog = false },
            onCreate = onCreateProject,
            onCreateContainerized = onCreateContainerizedProject,
            boilerplateTemplates = boilerplateTemplates,
            onCreateFromTemplate = onCreateProjectFromTemplate
        )
    }

    if (showContainerConfigDialog && activeProject != null) {
        ProjectContainerConfigDialog(
            project = activeProject,
            onDismiss = { showContainerConfigDialog = false },
            onSave = { cat, container, vibe, tags ->
                onUpdateProjectContainer(cat, container, vibe, tags)
                showContainerConfigDialog = false
            }
        )
    }

    if (showAddTaskDialog) {
        AddProjectTaskDialog(
            workforce = workforce,
            onDismiss = { showAddTaskDialog = false },
            onAdd = { title, desc, cat, prio, agent ->
                onAddTask(title, desc, cat, prio, agent)
                showAddTaskDialog = false
            }
        )
    }
}

@Composable
private fun OperatorTopHeader(
    accounts: List<EnterpriseAccountEntity>,
    activeAccount: EnterpriseAccountEntity?,
    projects: List<WorkspaceProjectEntity>,
    activeProject: WorkspaceProjectEntity?,
    taskCount: Int,
    activeAgentCount: Int,
    paneMode: OperatorPaneMode,
    vaultLockEnabled: Boolean,
    onSelectAccount: (Long) -> Unit,
    onSelectProject: (Long) -> Unit,
    onNewProject: () -> Unit,
    onSelectPaneMode: (OperatorPaneMode) -> Unit,
    onOpenContainerConfig: () -> Unit,
    onGenerateHandoff: () -> Unit,
    onLockVaultNow: () -> Unit
) {
    var accMenu by remember { mutableStateOf(false) }
    var projMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Isolated Account Selector
            Box {
                Surface(
                    onClick = { accMenu = true },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("account_switcher_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Default.Business, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                        Text(
                            text = activeAccount?.orgName ?: "Org",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Switch account", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                    }
                }
                DropdownMenu(expanded = accMenu, onDismissRequest = { accMenu = false }) {
                    accounts.forEach { acc ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(acc.orgName, fontWeight = FontWeight.SemiBold)
                                    Text("${acc.tierLabel} · ${acc.isolationNamespace}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            onClick = { onSelectAccount(acc.id); accMenu = false }
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Project Switcher with Category & Container metadata
                Box {
                    Surface(
                        onClick = { projMenu = true },
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.testTag("operator_project_switcher")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = activeProject?.name ?: "Project",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Switch project", modifier = Modifier.size(15.dp))
                        }
                    }
                    DropdownMenu(expanded = projMenu, onDismissRequest = { projMenu = false }) {
                        projects.forEach { proj ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(proj.name, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${proj.category} · ${proj.containerProfile}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = { onSelectProject(proj.id); projMenu = false }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("+ New Containerized Project", color = MaterialTheme.colorScheme.primary) },
                            leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            onClick = { projMenu = false; onNewProject() }
                        )
                    }
                }

                if (vaultLockEnabled) {
                    IconButton(
                        onClick = onLockVaultNow,
                        modifier = Modifier.size(34.dp).testTag("lock_vault_top_button")
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = "Lock Sovereign Vault",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Action Bar: Chat / Tasks / v0 Preview / Container Profile / Handoff
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = {
                    onSelectPaneMode(if (paneMode == OperatorPaneMode.PREVIEW) OperatorPaneMode.CHAT else OperatorPaneMode.PREVIEW)
                },
                shape = MaterialTheme.shapes.small,
                color = if (paneMode == OperatorPaneMode.PREVIEW) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                modifier = Modifier.testTag("toggle_v0_preview_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        Icons.Default.Visibility,
                        contentDescription = "Toggle Live Preview",
                        tint = if (paneMode == OperatorPaneMode.PREVIEW) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (paneMode == OperatorPaneMode.PREVIEW) "Chat" else "v0 Preview",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (paneMode == OperatorPaneMode.PREVIEW) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                    )
                }
            }

            Surface(
                onClick = {
                    onSelectPaneMode(if (paneMode == OperatorPaneMode.TASKS) OperatorPaneMode.CHAT else OperatorPaneMode.TASKS)
                },
                shape = MaterialTheme.shapes.small,
                color = if (paneMode == OperatorPaneMode.TASKS) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
                modifier = Modifier.testTag("toggle_tasks_board_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        Icons.Default.Checklist,
                        contentDescription = "Project Tasks Board",
                        tint = if (paneMode == OperatorPaneMode.TASKS) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (paneMode == OperatorPaneMode.TASKS) "Back to Chat" else "Tasks ($taskCount)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (paneMode == OperatorPaneMode.TASKS) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.secondary
                    )
                }
            }

            if (activeProject != null) {
                Surface(
                    onClick = onOpenContainerConfig,
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.testTag("project_container_badge_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = SovereignEmerald, modifier = Modifier.size(14.dp))
                        Text(
                            "${activeProject.category} · ${activeProject.containerProfile.substringBefore('_')}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Surface(
                onClick = onGenerateHandoff,
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.testTag("generate_handoff_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(15.dp))
                    Text("Handoff", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                }
            }
        }
    }
}

@Composable
private fun OperatorChatColumn(
    primaryOperatorName: String,
    messages: List<ParsedOperatorMessage>,
    pendingAttachments: List<UploadedAttachment>,
    prompt: String,
    isBusy: Boolean,
    onPromptChange: (String) -> Unit,
    onPickUploadFiles: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSend: () -> Unit,
    onApplyPatches: (Long, List<AgentPatch>) -> Unit,
    onRevertPatches: (Long, List<AgentPatch>) -> Unit,
    onOpenPreview: () -> Unit,
    onOpenInIde: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    val quickCommands = listOf(
        "SaaS Dashboard" to "Build a responsive enterprise SaaS analytics dashboard web app",
        "Kanban Board" to "Build an interactive Kanban project management board with Backlog, In Progress, and Shipped columns",
        "Finance Calc" to "Build a 12-month revenue and margin financial calculator web app",
        "Security Audit" to "Audit the entire workspace for zero-trust security, CSP headers, and secret leaks",
        "Kotlin Service" to "Build a Kotlin SHA-256 verification service module"
    )

    Column(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        // Chat Thread
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messages, key = { it.entity.id }) { msg ->
                OperatorMessageBubble(
                    primaryOperatorName = primaryOperatorName,
                    msg = msg,
                    onApply = { onApplyPatches(msg.entity.id, msg.patches) },
                    onRevert = { onRevertPatches(msg.entity.id, msg.patches) },
                    onOpenPreview = onOpenPreview,
                    onOpenInIde = onOpenInIde
                )
            }
        }

        // Quick Command Starters
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickCommands.forEach { (label, fullCmd) ->
                FilterChip(
                    selected = false,
                    onClick = { onPromptChange(fullCmd) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    }
                )
            }
        }

        // Pending File Upload Chips
        if (pendingAttachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                pendingAttachments.forEach { att ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(13.dp))
                            Text(att.fileName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            IconButton(onClick = { onRemoveAttachment(att.fileName) }, modifier = Modifier.size(18.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Remove attachment", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }
            }
        }

        // Operator Command Composer with File Upload
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onPickUploadFiles,
                    modifier = Modifier.testTag("upload_files_button")
                ) {
                    Icon(
                        Icons.Default.AttachFile,
                        contentDescription = "Upload files to Operator",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
                OutlinedTextField(
                    value = prompt,
                    onValueChange = onPromptChange,
                    placeholder = { Text("Command $primaryOperatorName (no coding needed)...", style = MaterialTheme.typography.bodySmall) },
                    maxLines = 3,
                    modifier = Modifier.weight(1f).testTag("operator_chat_input")
                )
                Button(
                    onClick = onSend,
                    enabled = prompt.isNotBlank() && !isBusy,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.testTag("operator_send_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send command", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun OperatorMessageBubble(
    primaryOperatorName: String,
    msg: ParsedOperatorMessage,
    onApply: () -> Unit,
    onRevert: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenInIde: () -> Unit
) {
    val isUser = msg.entity.senderRole == "USER"
    var showDiffs by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (isUser) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isUser) MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isUser) "YOU (COMMANDER)" else msg.entity.providerLabel.ifBlank { primaryOperatorName },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                if (!isUser && msg.patches.isNotEmpty()) {
                    StatusBeaconPill(
                        label = "${msg.patches.size} FILES · ${msg.entity.patchStatus}",
                        accentColor = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Attached Uploaded Files
            if (msg.attachments.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    msg.attachments.forEach { a ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "📎 ${a.fileName} (${a.sizeBytes}B)",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Multi-Agent Workforce Delegation Timeline
            if (msg.delegationSteps.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("WORKFORCE EXECUTION TRACE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                    msg.delegationSteps.forEach { step ->
                        Text(
                            text = "▸ $step",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = msg.entity.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Action Controls for Operator-Coded Artifacts
            if (!isUser && msg.patches.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (msg.entity.previewReady) {
                        Button(
                            onClick = onOpenPreview,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.size(5.dp))
                            Text("Live Preview", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenInIde,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.size(5.dp))
                        Text("Inspect Code", style = MaterialTheme.typography.labelMedium)
                    }
                    if (msg.entity.patchStatus != "APPLIED") {
                        OutlinedButton(onClick = onApply, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.size(5.dp))
                            Text("Apply", style = MaterialTheme.typography.labelMedium)
                        }
                    } else {
                        OutlinedButton(onClick = onRevert, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.size(5.dp))
                            Text("Undo", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    TextButton(onClick = { showDiffs = !showDiffs }) {
                        Text(if (showDiffs) "Hide Diff" else "View Diff", style = MaterialTheme.typography.labelSmall)
                        Icon(if (showDiffs) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }

                AnimatedVisibility(visible = showDiffs) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        msg.patches.forEach { patch ->
                            Text(
                                text = "${patch.action} · ${patch.relativePath}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            DiffPreviewBlock(diffLines = patch.diffLines)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveV0PreviewStage(
    previewHtml: String,
    previewConsole: List<String>,
    viewport: String,
    airGapEnforced: Boolean,
    onSelectViewport: (String) -> Unit,
    onRefresh: () -> Unit,
    onConsoleLog: (String) -> Unit,
    onOpenInIde: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text("v0 LIVE PREVIEW", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("MOBILE" to "Phone", "TABLET" to "Tab", "FULL" to "Full").forEach { (id, label) ->
                    FilterChip(
                        selected = viewport == id,
                        onClick = { onSelectViewport(id) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
                TextButton(onClick = onRefresh) { Text("Reload", style = MaterialTheme.typography.labelSmall) }
                TextButton(onClick = onOpenInIde) { Text("IDE", style = MaterialTheme.typography.labelSmall) }
            }
        }

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            val frameModifier = when (viewport) {
                "MOBILE" -> Modifier.widthIn(max = 370.dp).fillMaxSize()
                "TABLET" -> Modifier.widthIn(max = 680.dp).fillMaxSize()
                else -> Modifier.fillMaxSize()
            }
            SandboxedWebPreview(
                htmlContent = previewHtml,
                airGapEnforced = airGapEnforced,
                onConsoleLog = onConsoleLog,
                modifier = frameModifier
            )
        }

        if (previewConsole.isNotEmpty()) {
            Text(
                text = "Console: ${previewConsole.takeLast(2).joinToString(" | ")}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OperatorTasksBoard(
    activeProject: WorkspaceProjectEntity?,
    tasks: List<WorkspaceTaskEntity>,
    onOpenAddTask: () -> Unit,
    onUpdateStatus: (Long, String) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onRunWithAi: (WorkspaceTaskEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var statusFilter by remember { mutableStateOf("ALL") }
    val visibleTasks = remember(tasks, statusFilter) {
        if (statusFilter == "ALL") tasks else tasks.filter { it.status == statusFilter }
    }

    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Containerized Project Tasks (${tasks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${activeProject?.name ?: "Workspace"} · ${activeProject?.category ?: "GENERAL"} · ${activeProject?.containerProfile ?: "STRICT_SANDBOX"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onOpenAddTask,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("add_project_task_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("New Task", style = MaterialTheme.typography.labelMedium)
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("ALL", "BACKLOG", "IN_PROGRESS", "AI_REVIEW", "DONE").forEach { st ->
                FilterChip(
                    selected = statusFilter == st,
                    onClick = { statusFilter = st },
                    label = { Text(st.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        if (visibleTasks.isEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No tasks in this container yet. Create isolated engineering tasks and tap 'Run with AI' to have your Primary Operator build them directly into this project.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(visibleTasks, key = { it.id }) { task ->
                    val prioColor = when (task.priority) {
                        "CRITICAL", "HIGH" -> CrimsonLock
                        "MEDIUM" -> AmberSignal
                        else -> ElectricCyan
                    }
                    val nextStatus = when (task.status) {
                        "BACKLOG" -> "IN_PROGRESS"
                        "IN_PROGRESS" -> "AI_REVIEW"
                        "AI_REVIEW" -> "DONE"
                        else -> "BACKLOG"
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusBeaconPill(task.priority, prioColor)
                            }
                            if (task.description.isNotBlank()) {
                                Text(
                                    text = task.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${task.category} · ${task.status.replace('_', ' ')} · Lead: ${task.assignedAgentName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(
                                        onClick = { onRunWithAi(task) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("run_task_ai_${task.id}")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Run with AI", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { onUpdateStatus(task.id, nextStatus) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("-> ${nextStatus.replace('_', ' ')}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                IconButton(onClick = { onDeleteTask(task.id) }) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete task",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddProjectTaskDialog(
    workforce: List<WorkforceAgentEntity>,
    onDismiss: () -> Unit,
    onAdd: (title: String, description: String, category: String, priority: String, assignedAgent: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("FEATURE") }
    var priority by remember { mutableStateOf("HIGH") }
    var assignedAgent by remember { mutableStateOf(workforce.firstOrNull()?.name ?: "Aegis Primary Operator") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Containerized Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("task_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Acceptance Criteria / Notes") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelSmall)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("FEATURE", "BUGFIX", "SECURITY", "DEVOPS", "DESIGN", "REFACTOR").forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Text("Priority", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("LOW", "MEDIUM", "HIGH", "CRITICAL").forEach { p ->
                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                if (workforce.isNotEmpty()) {
                    Text("Assigned Specialist", style = MaterialTheme.typography.labelSmall)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        workforce.forEach { agent ->
                            FilterChip(
                                selected = assignedAgent == agent.name,
                                onClick = { assignedAgent = agent.name },
                                label = { Text(agent.name.substringBefore(' '), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onAdd(title, description, category, priority, assignedAgent) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_task_button")
            ) {
                Text("Create Task")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ProjectContainerConfigDialog(
    project: WorkspaceProjectEntity,
    onDismiss: () -> Unit,
    onSave: (category: String, containerProfile: String, vibeMode: String, tagsCsv: String) -> Unit
) {
    var category by remember(project.id) { mutableStateOf(project.category) }
    var containerProfile by remember(project.id) { mutableStateOf(project.containerProfile) }
    var vibeMode by remember(project.id) { mutableStateOf(project.vibeMode) }
    var tagsCsv by remember(project.id) { mutableStateOf(project.tagsCsv) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Container & Vibe Settings: ${project.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Project Category", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("WEB_APP", "MOBILE_ANDROID", "AI_ML", "BACKEND_API", "DEVOPS_INFRA", "CLIENT_WORK", "RESEARCH").forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.replace('_', ' '), style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Text("Container Isolation Profile", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("STRICT_SANDBOX", "AIR_GAPPED_VAULT", "DEV_CONTAINER", "STAGING_ISOLATED").forEach { p ->
                        FilterChip(selected = containerProfile == p, onClick = { containerProfile = p }, label = { Text(p.replace('_', ' '), style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Text("AI Vibe Mode", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("VIBE_BUILDER", "PRODUCTION_ENGINEER", "ARCHITECT_DEEP", "RAPID_PROTOTYPE", "SECURITY_HARDEN").forEach { v ->
                        FilterChip(selected = vibeMode == v, onClick = { vibeMode = v }, label = { Text(v.replace('_', ' '), style = MaterialTheme.typography.labelSmall) })
                    }
                }
                OutlinedTextField(
                    value = tagsCsv,
                    onValueChange = { tagsCsv = it },
                    label = { Text("Workspace Tags (comma-separated)") },
                    placeholder = { Text("samsung, kotlin, prod") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(category, containerProfile, vibeMode, tagsCsv) }) {
                Text("Apply Container Policy")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
