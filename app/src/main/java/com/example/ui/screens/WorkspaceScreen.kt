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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.WorkspaceFileEntity
import com.example.data.local.WorkspaceProjectEntity
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.ParsedBoilerplateTemplate
import com.example.engine.ide.CodeDiagnostic
import com.example.engine.ide.CodeSyntaxVisualTransformation
import com.example.engine.ide.DiagnosticSeverity
import com.example.engine.ide.TerminalEntry
import com.example.ui.BottomPaneTab
import com.example.ui.EditorBufferState
import com.example.ui.components.CreateSnapshotDialog
import com.example.ui.components.NewFileDialog
import com.example.ui.components.NewProjectDialog
import com.example.ui.components.SandboxedWebPreview
import com.example.ui.components.StatusBeaconPill
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald
import com.example.ui.theme.codeEditorTextStyle

@Composable
fun WorkspaceScreen(
    projects: List<WorkspaceProjectEntity>,
    selectedProjectId: Long?,
    files: List<WorkspaceFileEntity>,
    buffer: EditorBufferState,
    diagnostics: List<CodeDiagnostic>,
    terminalLogs: List<TerminalEntry>,
    previewHtml: String,
    previewConsole: List<String>,
    settings: SovereignSettings,
    webServerLive: Boolean,
    onSelectProject: (Long) -> Unit,
    onCreateProject: (String, String, String) -> Unit,
    boilerplateTemplates: List<ParsedBoilerplateTemplate> = emptyList(),
    onCreateProjectFromTemplate: ((String, String, Long, String, String, String) -> Unit)? = null,
    onOpenFile: (WorkspaceFileEntity) -> Unit,
    onCreateFile: (String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onInsertSnippet: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onFormat: () -> Unit,
    onCommitSnapshot: (String) -> Unit,
    onRunTerminalCommand: (String) -> Unit,
    onRefreshPreview: () -> Unit,
    onPreviewConsoleLog: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showSnapshotDialog by remember { mutableStateOf(false) }
    var showCompactExplorer by remember { mutableStateOf(false) }
    var showBottomPane by remember { mutableStateOf(true) }
    var bottomTab by remember { mutableStateOf(BottomPaneTab.TERMINAL) }

    val activeProject = projects.find { it.id == selectedProjectId }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Top Sovereign IDE Command Bar
        WorkspaceTopBar(
            projects = projects,
            activeProject = activeProject,
            isDirty = buffer.isDirty,
            airGapEnforced = settings.airGapEnforced,
            webServerLive = webServerLive,
            onSelectProject = onSelectProject,
            onToggleExplorer = { showCompactExplorer = !showCompactExplorer },
            onNewProject = { showNewProjectDialog = true },
            onNewFile = { showNewFileDialog = true },
            onSave = onSave,
            onFormat = onFormat,
            onSnapshot = { showSnapshotDialog = true },
            onRunPreview = {
                onRefreshPreview()
                bottomTab = BottomPaneTab.PREVIEW
                showBottomPane = true
            }
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Adaptive Samsung Phone vs Samsung DeX / Fold Layout
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isExpandedDex = maxWidth >= 820.dp

            if (isExpandedDex) {
                // Samsung DeX / Galaxy Z Fold 3-Pane Desktop IDE Layout
                Row(modifier = Modifier.fillMaxSize()) {
                    FileExplorerPane(
                        files = files,
                        activeFilePath = buffer.activeFilePath,
                        onOpenFile = onOpenFile,
                        onNewFile = { showNewFileDialog = true },
                        onDeleteFile = onDeleteFile,
                        modifier = Modifier.width(230.dp).fillMaxHeight()
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(modifier = Modifier.weight(1.25f).fillMaxHeight()) {
                        CodeEditorPane(
                            buffer = buffer,
                            settings = settings,
                            onContentChange = onContentChange,
                            onInsertSnippet = onInsertSnippet,
                            onUndo = onUndo,
                            onRedo = onRedo,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    UtilityToolPane(
                        activeTab = bottomTab,
                        onSelectTab = {
                            bottomTab = it
                            if (it == BottomPaneTab.PREVIEW) onRefreshPreview()
                        },
                        diagnostics = diagnostics,
                        terminalLogs = terminalLogs,
                        previewHtml = previewHtml,
                        previewConsole = previewConsole,
                        airGapEnforced = settings.airGapEnforced,
                        onRunTerminalCommand = onRunTerminalCommand,
                        onRefreshPreview = onRefreshPreview,
                        onPreviewConsoleLog = onPreviewConsoleLog,
                        onCollapse = null,
                        modifier = Modifier.weight(0.85f).fillMaxHeight()
                    )
                }
            } else {
                // Samsung Galaxy Handheld Compact / Medium Layout
                Column(modifier = Modifier.fillMaxSize()) {
                    // Open File Tabs Strip
                    FileTabsBar(
                        files = files,
                        activeFilePath = buffer.activeFilePath,
                        isDirty = buffer.isDirty,
                        onOpenFile = onOpenFile,
                        onToggleExplorer = { showCompactExplorer = !showCompactExplorer }
                    )

                    // Collapsible File Drawer inline for compact phones
                    AnimatedVisibility(visible = showCompactExplorer) {
                        FileExplorerPane(
                            files = files,
                            activeFilePath = buffer.activeFilePath,
                            onOpenFile = {
                                onOpenFile(it)
                                showCompactExplorer = false
                            },
                            onNewFile = { showNewFileDialog = true },
                            onDeleteFile = onDeleteFile,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .border(
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                )
                        )
                    }

                    // Main Code Editor
                    CodeEditorPane(
                        buffer = buffer,
                        settings = settings,
                        onContentChange = onContentChange,
                        onInsertSnippet = onInsertSnippet,
                        onUndo = onUndo,
                        onRedo = onRedo,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )

                    // Bottom Pane Toggle Header / Expandable Tool Deck
                    if (!showBottomPane) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showBottomPane = true }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Terminal,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        "SHELL · DIAGNOSTICS (${diagnostics.size}) · PREVIEW",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    Icons.Default.ExpandLess,
                                    contentDescription = "Expand tool pane",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        UtilityToolPane(
                            activeTab = bottomTab,
                            onSelectTab = {
                                bottomTab = it
                                if (it == BottomPaneTab.PREVIEW) onRefreshPreview()
                            },
                            diagnostics = diagnostics,
                            terminalLogs = terminalLogs,
                            previewHtml = previewHtml,
                            previewConsole = previewConsole,
                            airGapEnforced = settings.airGapEnforced,
                            onRunTerminalCommand = onRunTerminalCommand,
                            onRefreshPreview = onRefreshPreview,
                            onPreviewConsoleLog = onPreviewConsoleLog,
                            onCollapse = { showBottomPane = false },
                            modifier = Modifier.fillMaxWidth().height(235.dp)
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
            boilerplateTemplates = boilerplateTemplates,
            onCreateFromTemplate = onCreateProjectFromTemplate
        )
    }
    if (showNewFileDialog) {
        NewFileDialog(
            onDismiss = { showNewFileDialog = false },
            onCreate = onCreateFile
        )
    }
    if (showSnapshotDialog) {
        CreateSnapshotDialog(
            onDismiss = { showSnapshotDialog = false },
            onCommit = onCommitSnapshot
        )
    }
}

@Composable
private fun WorkspaceTopBar(
    projects: List<WorkspaceProjectEntity>,
    activeProject: WorkspaceProjectEntity?,
    isDirty: Boolean,
    airGapEnforced: Boolean,
    webServerLive: Boolean,
    onSelectProject: (Long) -> Unit,
    onToggleExplorer: () -> Unit,
    onNewProject: () -> Unit,
    onNewFile: () -> Unit,
    onSave: () -> Unit,
    onFormat: () -> Unit,
    onSnapshot: () -> Unit,
    onRunPreview: () -> Unit
) {
    var projectMenuExpanded by remember { mutableStateOf(false) }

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
            Box {
                Row(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                        .clickable { projectMenuExpanded = true }
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("project_selector_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = activeProject?.name ?: "Select Workspace",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = "Switch project",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = projectMenuExpanded,
                    onDismissRequest = { projectMenuExpanded = false }
                ) {
                    projects.forEach { proj ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(proj.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        proj.templateType,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                onSelectProject(proj.id)
                                projectMenuExpanded = false
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("+ New Sovereign Workspace", color = MaterialTheme.colorScheme.primary) },
                        leadingIcon = {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        onClick = {
                            projectMenuExpanded = false
                            onNewProject()
                        }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusBeaconPill(
                    label = if (airGapEnforced) "AIR-GAP" else "LOCAL",
                    accentColor = if (airGapEnforced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                )
                if (webServerLive) {
                    StatusBeaconPill(label = "WEB LIVE", accentColor = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        // Action Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarChipButton(
                label = "Files",
                icon = Icons.Default.FolderOpen,
                accent = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onToggleExplorer,
                tag = "toggle_files_button"
            )
            ToolbarChipButton(
                label = if (isDirty) "Save*" else "Saved",
                icon = Icons.Default.Save,
                accent = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onSave,
                tag = "save_file_button"
            )
            ToolbarChipButton(
                label = "Run",
                icon = Icons.Default.PlayArrow,
                accent = MaterialTheme.colorScheme.primary,
                onClick = onRunPreview,
                tag = "run_preview_button"
            )
            ToolbarChipButton(
                label = "Format",
                icon = Icons.AutoMirrored.Filled.FormatIndentIncrease,
                accent = MaterialTheme.colorScheme.secondary,
                onClick = onFormat,
                tag = "format_file_button"
            )
            ToolbarChipButton(
                label = "Snapshot",
                icon = Icons.Default.BookmarkAdd,
                accent = MaterialTheme.colorScheme.tertiary,
                onClick = onSnapshot,
                tag = "commit_snapshot_button"
            )
            ToolbarChipButton(
                label = "+ File",
                icon = Icons.Default.Add,
                accent = MaterialTheme.colorScheme.onSurface,
                onClick = onNewFile,
                tag = "new_file_button"
            )
        }
    }
}

@Composable
private fun ToolbarChipButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = accent)
        }
    }
}

@Composable
private fun FileTabsBar(
    files: List<WorkspaceFileEntity>,
    activeFilePath: String?,
    isDirty: Boolean,
    onOpenFile: (WorkspaceFileEntity) -> Unit,
    onToggleExplorer: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        files.forEach { file ->
            val selected = file.relativePath == activeFilePath
            Surface(
                onClick = { onOpenFile(file) },
                shape = RoundedCornerShape(7.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = file.relativePath.substringAfterLast('/'),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (selected && isDirty) {
                        Text("●", color = MaterialTheme.colorScheme.tertiary, fontSize = 9.sp)
                    }
                }
            }
        }
        if (files.isEmpty()) {
            TextButton(onClick = onToggleExplorer) {
                Text("No files yet — tap + File", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun FileExplorerPane(
    files: List<WorkspaceFileEntity>,
    activeFilePath: String?,
    onOpenFile: (WorkspaceFileEntity) -> Unit,
    onNewFile: () -> Unit,
    onDeleteFile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.background(MaterialTheme.colorScheme.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "SANDBOX TREE (${files.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            IconButton(
                onClick = onNewFile,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.cd_create_file),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(files, key = { it.id }) { file ->
                val isSelected = file.relativePath == activeFilePath
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        )
                        .clickable { onOpenFile(file) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Description,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                text = file.relativePath,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${file.language} · ${file.sha256.take(8)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = { onDeleteFile(file.relativePath) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_file),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeEditorPane(
    buffer: EditorBufferState,
    settings: SovereignSettings,
    onContentChange: (String) -> Unit,
    onInsertSnippet: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val editorStyle = remember(settings.editorFontSizeSp) {
        codeEditorTextStyle(settings.editorFontSizeSp)
    }
    val visualTransformation = remember(buffer.language) {
        CodeSyntaxVisualTransformation(buffer.language)
    }
    val lineCount = remember(buffer.content) {
        buffer.content.count { it == '\n' } + 1
    }

    Column(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        if (buffer.activeFilePath == null) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                    Text("No active file selected", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Create a new file or select one from the workspace tree.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            // Editor Body with Line Numbers
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(vScroll)
            ) {
                // Monospace Line Gutter
                Column(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    val gutterText = remember(lineCount) {
                        (1..lineCount).joinToString("\n")
                    }
                    Text(
                        text = gutterText,
                        style = editorStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f))
                    )
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val codeFieldModifier = if (settings.wordWrap) {
                    Modifier.weight(1f).padding(12.dp)
                } else {
                    Modifier.weight(1f).horizontalScroll(hScroll).padding(12.dp)
                }
                BasicTextField(
                    value = buffer.content,
                    onValueChange = onContentChange,
                    textStyle = editorStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = visualTransformation,
                    modifier = codeFieldModifier.testTag("code_editor_input")
                )
            }

            // Samsung Touchscreen Quick-Symbol & Undo/Redo Accessory Bar
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AccessoryIconKey(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    desc = "Undo",
                    enabled = buffer.undoStack.isNotEmpty(),
                    onClick = onUndo
                )
                AccessoryIconKey(
                    icon = Icons.AutoMirrored.Filled.Redo,
                    desc = "Redo",
                    enabled = buffer.redoStack.isNotEmpty(),
                    onClick = onRedo
                )
                val keys = listOf(
                    "TAB" to "  ",
                    "{ }" to "{\n  \n}",
                    "( )" to "()",
                    "[ ]" to "[]",
                    "< >" to "<>",
                    "=>" to " => ",
                    ";" to ";",
                    "//" to "// ",
                    "\"" to "\"\""
                )
                keys.forEach { (label, snippet) ->
                    Surface(
                        onClick = { onInsertSnippet(snippet) },
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = label,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessoryIconKey(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp).size(16.dp)
        )
    }
}

@Composable
private fun UtilityToolPane(
    activeTab: BottomPaneTab,
    onSelectTab: (BottomPaneTab) -> Unit,
    diagnostics: List<CodeDiagnostic>,
    terminalLogs: List<TerminalEntry>,
    previewHtml: String,
    previewConsole: List<String>,
    airGapEnforced: Boolean,
    onRunTerminalCommand: (String) -> Unit,
    onRefreshPreview: () -> Unit,
    onPreviewConsoleLog: (String) -> Unit,
    onCollapse: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    var commandInput by remember { mutableStateOf("") }

    Column(modifier = modifier.background(MaterialTheme.colorScheme.surface)) {
        // Tab strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ToolTabChip(
                    label = "SHELL",
                    icon = Icons.Default.Terminal,
                    selected = activeTab == BottomPaneTab.TERMINAL,
                    onClick = { onSelectTab(BottomPaneTab.TERMINAL) }
                )
                ToolTabChip(
                    label = "ISSUES (${diagnostics.size})",
                    icon = Icons.Default.BugReport,
                    selected = activeTab == BottomPaneTab.DIAGNOSTICS,
                    onClick = { onSelectTab(BottomPaneTab.DIAGNOSTICS) }
                )
                ToolTabChip(
                    label = "PREVIEW",
                    icon = Icons.Default.Visibility,
                    selected = activeTab == BottomPaneTab.PREVIEW,
                    onClick = { onSelectTab(BottomPaneTab.PREVIEW) }
                )
            }
            if (onCollapse != null) {
                IconButton(onClick = onCollapse, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.ExpandMore,
                        contentDescription = "Collapse tool pane",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        when (activeTab) {
            BottomPaneTab.TERMINAL -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(terminalLogs, key = { it.id }) { entry ->
                        Column {
                            if (entry.command.isNotBlank()) {
                                Text(
                                    text = "aegis$ ${entry.command}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (entry.output.isNotBlank()) {
                                Text(
                                    text = entry.output,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = if (entry.isError) CrimsonLock else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = commandInput,
                        onValueChange = { commandInput = it },
                        placeholder = {
                            Text(
                                "ls, analyze, status, grep, snapshot...",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp
                            )
                        },
                        singleLine = true,
                        textStyle = codeEditorTextStyle(12).copy(color = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("terminal_command_input")
                    )
                    IconButton(
                        onClick = {
                            if (commandInput.isNotBlank()) {
                                onRunTerminalCommand(commandInput)
                                commandInput = ""
                            }
                        },
                        modifier = Modifier.testTag("terminal_send_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Run command",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            BottomPaneTab.DIAGNOSTICS -> {
                if (diagnostics.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "✓ Zero syntax or Zero-Trust security issues detected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(diagnostics) { d ->
                            val tint = when (d.severity) {
                                DiagnosticSeverity.ERROR, DiagnosticSeverity.SECURITY -> CrimsonLock
                                DiagnosticSeverity.WARNING -> AmberSignal
                                DiagnosticSeverity.INFO -> ElectricCyan
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(1.dp, tint.copy(alpha = 0.35f), MaterialTheme.shapes.small)
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = d.code,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tint,
                                    fontWeight = FontWeight.Bold
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${d.filePath}:${d.line}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = d.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            BottomPaneTab.PREVIEW -> {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (airGapEnforced) "AIR-GAPPED SANDBOX WEBVIEW" else "LOCAL PREVIEW WEBVIEW",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(onClick = onRefreshPreview, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("Reload", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    SandboxedWebPreview(
                        htmlContent = previewHtml,
                        airGapEnforced = airGapEnforced,
                        onConsoleLog = onPreviewConsoleLog,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                    if (previewConsole.isNotEmpty()) {
                        Text(
                            text = previewConsole.takeLast(2).joinToString(" | "),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolTabChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
