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
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Visibility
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
import com.example.data.preferences.LlmProviderType
import com.example.data.preferences.SovereignSettings
import com.example.engine.ai.AgentPatch
import com.example.engine.ai.ParsedOperatorMessage
import com.example.engine.ai.UploadedAttachment
import com.example.ui.components.DiffPreviewBlock
import com.example.ui.components.NewProjectDialog
import com.example.ui.components.SandboxedWebPreview
import com.example.ui.components.StatusBeaconPill
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun OperatorScreen(
    accounts: List<EnterpriseAccountEntity>,
    activeAccount: EnterpriseAccountEntity?,
    projects: List<WorkspaceProjectEntity>,
    activeProject: WorkspaceProjectEntity?,
    workforce: List<WorkforceAgentEntity>,
    messages: List<ParsedOperatorMessage>,
    pendingAttachments: List<UploadedAttachment>,
    previewHtml: String,
    previewConsole: List<String>,
    settings: SovereignSettings,
    isBusy: Boolean,
    onSelectAccount: (Long) -> Unit,
    onSelectProject: (Long) -> Unit,
    onCreateProject: (String, String, String) -> Unit,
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
    var showPreviewOnPhone by remember { mutableStateOf(false) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var previewViewport by remember { mutableStateOf("FULL") } // MOBILE, TABLET, FULL

    val activeAgentCount = workforce.count { it.enabled }
    val primaryOperator = workforce.find { it.role == "PRIMARY_OPERATOR" }?.name ?: "Aegis Operator"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Enterprise Account + Project + Live Preview Header
        OperatorTopHeader(
            accounts = accounts,
            activeAccount = activeAccount,
            projects = projects,
            activeProject = activeProject,
            activeAgentCount = activeAgentCount,
            showPreviewOnPhone = showPreviewOnPhone,
            onSelectAccount = onSelectAccount,
            onSelectProject = onSelectProject,
            onNewProject = { showNewProjectDialog = true },
            onTogglePreview = {
                if (!showPreviewOnPhone) onRefreshPreview()
                showPreviewOnPhone = !showPreviewOnPhone
            },
            onGenerateHandoff = onGenerateHandoff
        )

        // Transparent AI Runtime Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = when {
                    settings.airGapEnforced -> "Air-Gapped Offline Operator · Firebase AI disabled"
                    settings.llmProvider == LlmProviderType.ON_DEVICE_AUTONOMOUS ->
                        "Offline Operator Mode · Connect Local Ollama/LLM or enable Firebase for Gemini"
                    else -> "Live Local LLM: ${settings.llmModelName} @ ${settings.llmEndpointUrl}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            StatusBeaconPill(
                label = "$activeAgentCount AGENTS",
                accentColor = MaterialTheme.colorScheme.primary
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Adaptive Samsung Phone vs Samsung DeX / Fold Split View
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isSplitDesktop = maxWidth >= 820.dp

            if (isSplitDesktop) {
                Row(modifier = Modifier.fillMaxSize()) {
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
                if (showPreviewOnPhone) {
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
                        onOpenPreview = {
                            onRefreshPreview()
                            showPreviewOnPhone = true
                        },
                        onOpenInIde = onOpenInIde,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    if (showNewProjectDialog) {
        NewProjectDialog(
            onDismiss = { showNewProjectDialog = false },
            onCreate = onCreateProject
        )
    }
}

@Composable
private fun OperatorTopHeader(
    accounts: List<EnterpriseAccountEntity>,
    activeAccount: EnterpriseAccountEntity?,
    projects: List<WorkspaceProjectEntity>,
    activeProject: WorkspaceProjectEntity?,
    activeAgentCount: Int,
    showPreviewOnPhone: Boolean,
    onSelectAccount: (Long) -> Unit,
    onSelectProject: (Long) -> Unit,
    onNewProject: () -> Unit,
    onTogglePreview: () -> Unit,
    onGenerateHandoff: () -> Unit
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

            // Project Switcher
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
                            text = { Text(proj.name) },
                            onClick = { onSelectProject(proj.id); projMenu = false }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("+ New Project", color = MaterialTheme.colorScheme.primary) },
                        leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = { projMenu = false; onNewProject() }
                    )
                }
            }
        }

        // Action Bar
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onTogglePreview,
                shape = MaterialTheme.shapes.small,
                color = if (showPreviewOnPhone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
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
                        tint = if (showPreviewOnPhone) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (showPreviewOnPhone) "Back to Operator Chat" else "v0 Live Preview",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (showPreviewOnPhone) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                    )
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
                    Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(15.dp))
                    Text("Handoff Brief", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                }
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(15.dp))
                    Text("Workforce: $activeAgentCount", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
