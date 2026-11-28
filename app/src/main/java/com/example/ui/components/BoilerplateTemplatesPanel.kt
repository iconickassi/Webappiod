package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.WorkspaceProjectEntity
import com.example.data.repository.BoilerplateFileSpec
import com.example.data.repository.LedgerStorageMetrics
import com.example.data.repository.ParsedBoilerplateTemplate
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald

@Composable
fun BoilerplateTemplatesStudioPanel(
    activeProject: WorkspaceProjectEntity?,
    templates: List<ParsedBoilerplateTemplate>,
    onSaveTemplate: (
        existingId: Long,
        name: String,
        stackLabel: String,
        description: String,
        defaultCategory: String,
        defaultContainerProfile: String,
        defaultVibeMode: String,
        folders: List<String>,
        files: List<BoilerplateFileSpec>
    ) -> Unit,
    onCaptureActiveProjectAsTemplate: (name: String, stackLabel: String, description: String) -> Unit,
    onDeleteTemplate: (Long) -> Unit,
    onLaunchProjectFromTemplate: (name: String, description: String, templateId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var stackFilter by remember { mutableStateOf("ALL") }
    var showEditorDialog by remember { mutableStateOf(false) }
    var editingTemplate by remember { mutableStateOf<ParsedBoilerplateTemplate?>(null) }
    var showCaptureDialog by remember { mutableStateOf(false) }
    var launchingTemplate by remember { mutableStateOf<ParsedBoilerplateTemplate?>(null) }
    var expandedTemplateId by remember { mutableStateOf<Long?>(null) }

    val availableStacks = remember(templates) {
        listOf("ALL") + templates.map { it.entity.stackLabel }.distinct().sorted()
    }
    val visibleTemplates = remember(templates, stackFilter) {
        if (stackFilter == "ALL") templates else templates.filter { it.entity.stackLabel == stackFilter }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Header & Actions Card
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Reusable Boilerplate Stack Templates (${templates.size})", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Save and reuse folder structures, starter files, and container profiles across development stacks. Supports {{PROJECT_NAME}} and {{PROJECT_SLUG}} tokens.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        editingTemplate = null
                        showEditorDialog = true
                    },
                    modifier = Modifier.weight(1f).testTag("create_custom_template_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("New Stack Template", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { showCaptureDialog = true },
                    enabled = activeProject != null,
                    modifier = Modifier.weight(1f).testTag("capture_workspace_template_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Save Current Workspace", style = MaterialTheme.typography.labelMedium)
                }
            }
            if (availableStacks.size > 1) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableStacks.forEach { stack ->
                        FilterChip(
                            selected = stackFilter == stack,
                            onClick = { stackFilter = stack },
                            label = { Text(stack.replace('_', ' '), style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("template_stack_filter_$stack")
                        )
                    }
                }
            }
        }

        // Template Cards
        if (visibleTemplates.isEmpty()) {
            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "No boilerplate templates match this stack filter yet. Create a custom template or capture your active project above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            visibleTemplates.forEach { parsed ->
                val tmpl = parsed.entity
                val isExpanded = expandedTemplateId == tmpl.id
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(tmpl.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                StatusBeaconPill(tmpl.stackLabel, ElectricCyan)
                                StatusBeaconPill(
                                    if (tmpl.isBuiltIn) "BUILT-IN" else "CUSTOM",
                                    if (tmpl.isBuiltIn) SovereignEmerald else AmberSignal
                                )
                            }
                            if (tmpl.description.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    tmpl.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${parsed.folders.size} folder(s) · ${parsed.files.size} file(s) · ${tmpl.defaultCategory} · ${tmpl.defaultContainerProfile}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan.copy(alpha = 0.9f),
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }

                    if (parsed.folders.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            parsed.folders.forEach { folder ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.FolderOpen,
                                            contentDescription = null,
                                            tint = AmberSignal,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            folder,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { launchingTemplate = parsed },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("use_template_${tmpl.id}")
                            ) {
                                Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Use Template", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { expandedTemplateId = if (isExpanded) null else tmpl.id },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.size(4.dp))
                                Text(if (isExpanded) "Hide Files" else "Inspect Files", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    editingTemplate = parsed
                                    showEditorDialog = true
                                }
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit or clone template")
                            }
                            if (!tmpl.isBuiltIn) {
                                IconButton(onClick = { onDeleteTemplate(tmpl.id) }) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete custom template",
                                        tint = CrimsonLock
                                    )
                                }
                            }
                        }
                    }

                    if (isExpanded) {
                        Spacer(Modifier.height(8.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Starter File Configuration", style = MaterialTheme.typography.labelMedium, color = SovereignEmerald)
                            parsed.files.forEach { fileSpec ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        fileSpec.path,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ElectricCyan
                                    )
                                    Text(
                                        fileSpec.content.lineSequence().take(3).joinToString("\n").take(180),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        BoilerplateTemplateEditorDialog(
            existing = editingTemplate,
            onDismiss = { showEditorDialog = false },
            onSave = { existingId, name, stackLabel, description, category, container, vibe, folders, files ->
                onSaveTemplate(existingId, name, stackLabel, description, category, container, vibe, folders, files)
                showEditorDialog = false
            }
        )
    }

    if (showCaptureDialog && activeProject != null) {
        CaptureWorkspaceTemplateDialog(
            project = activeProject,
            onDismiss = { showCaptureDialog = false },
            onCapture = { name, stack, desc ->
                onCaptureActiveProjectAsTemplate(name, stack, desc)
                showCaptureDialog = false
            }
        )
    }

    launchingTemplate?.let { target ->
        LaunchProjectFromTemplateDialog(
            template = target,
            onDismiss = { launchingTemplate = null },
            onLaunch = { name, desc ->
                onLaunchProjectFromTemplate(name, desc, target.entity.id)
                launchingTemplate = null
            }
        )
    }
}

@Composable
private fun BoilerplateTemplateEditorDialog(
    existing: ParsedBoilerplateTemplate?,
    onDismiss: () -> Unit,
    onSave: (
        existingId: Long,
        name: String,
        stackLabel: String,
        description: String,
        category: String,
        containerProfile: String,
        vibeMode: String,
        folders: List<String>,
        files: List<BoilerplateFileSpec>
    ) -> Unit
) {
    // Editing a built-in template saves a custom editable copy (id = 0) so built-ins remain pristine.
    val targetId = if (existing != null && !existing.entity.isBuiltIn) existing.entity.id else 0L
    var name by remember(existing?.entity?.id) {
        mutableStateOf(
            when {
                existing == null -> ""
                existing.entity.isBuiltIn -> "${existing.entity.name} (Custom)"
                else -> existing.entity.name
            }
        )
    }
    var stackLabel by remember(existing?.entity?.id) { mutableStateOf(existing?.entity?.stackLabel ?: "WEB_STACK") }
    var description by remember(existing?.entity?.id) { mutableStateOf(existing?.entity?.description.orEmpty()) }
    var defaultCategory by remember(existing?.entity?.id) { mutableStateOf(existing?.entity?.defaultCategory ?: "WEB_APP") }
    var defaultContainer by remember(existing?.entity?.id) { mutableStateOf(existing?.entity?.defaultContainerProfile ?: "STRICT_SANDBOX") }
    var defaultVibe by remember(existing?.entity?.id) { mutableStateOf(existing?.entity?.defaultVibeMode ?: "VIBE_BUILDER") }
    var foldersText by remember(existing?.entity?.id) {
        mutableStateOf(existing?.folders?.joinToString("\n") ?: "src/core\nconfig\ntests")
    }
    val files = remember(existing?.entity?.id) {
        mutableStateListOf<Pair<String, String>>().apply {
            if (existing != null && existing.files.isNotEmpty()) {
                existing.files.forEach { add(it.path to it.content) }
            } else {
                add("README.md" to "# {{PROJECT_NAME}}\n\nScaffolded from reusable stack template.\n")
                add("config/stack.json" to "{\n  \"name\": \"{{PROJECT_NAME}}\",\n  \"slug\": \"{{PROJECT_SLUG}}\"\n}\n")
            }
        }
    }

    val stackPresets = listOf("WEB_STACK", "KOTLIN_ANDROID", "PYTHON_FASTAPI", "TYPESCRIPT_REACT", "RUST_CLI", "GO_SERVICE", "CUSTOM")
    val categories = listOf("WEB_APP", "MOBILE_ANDROID", "BACKEND_API", "AI_ML", "DEVOPS_INFRA", "CLIENT_WORK")
    val containers = listOf("STRICT_SANDBOX", "AIR_GAPPED_VAULT", "DEV_CONTAINER", "STAGING_ISOLATED")
    val vibes = listOf("VIBE_BUILDER", "PRODUCTION_ENGINEER", "ARCHITECT_DEEP", "RAPID_PROTOTYPE", "SECURITY_HARDEN")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (targetId == 0L) "Create Stack Boilerplate Template" else "Edit Boilerplate Template") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Template Name") },
                    placeholder = { Text("e.g. Next.js + Tailwind Zero-Trust") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("template_editor_name_input")
                )
                Text("Development Stack", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    stackPresets.forEach { preset ->
                        FilterChip(
                            selected = stackLabel == preset,
                            onClick = { stackLabel = preset },
                            label = { Text(preset.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Stack Description") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Default Category", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { c ->
                        FilterChip(
                            selected = defaultCategory == c,
                            onClick = { defaultCategory = c },
                            label = { Text(c.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Container Profile", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    containers.forEach { p ->
                        FilterChip(
                            selected = defaultContainer == p,
                            onClick = { defaultContainer = p },
                            label = { Text(p.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Default AI Vibe Mode", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    vibes.forEach { v ->
                        FilterChip(
                            selected = defaultVibe == v,
                            onClick = { defaultVibe = v },
                            label = { Text(v.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = foldersText,
                    onValueChange = { foldersText = it },
                    label = { Text("Folder Structure (one relative path per line)") },
                    placeholder = { Text("src/components\nsrc/api\nconfig\ntests") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("template_editor_folders_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Initial Starter Files (${files.size})", style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = { files.add("src/file_${files.size + 1}.txt" to "") }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Add File")
                    }
                }

                files.forEachIndexed { idx, (filePath, fileContent) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = filePath,
                                onValueChange = { files[idx] = it to fileContent },
                                label = { Text("Relative File Path") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            if (files.size > 1) {
                                IconButton(onClick = { files.removeAt(idx) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove file", tint = CrimsonLock)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = fileContent,
                            onValueChange = { files[idx] = filePath to it },
                            label = { Text("Starter Content (supports {{PROJECT_NAME}})") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val folderList = foldersText.lines().map { it.trim() }.filter { it.isNotBlank() }
                    val fileSpecs = files.mapNotNull { (p, c) ->
                        p.trim().takeIf { it.isNotBlank() }?.let { BoilerplateFileSpec(it, c) }
                    }
                    onSave(targetId, name, stackLabel, description, defaultCategory, defaultContainer, defaultVibe, folderList, fileSpecs)
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_save_template_button")
            ) {
                Text("Save Template")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CaptureWorkspaceTemplateDialog(
    project: WorkspaceProjectEntity,
    onDismiss: () -> Unit,
    onCapture: (name: String, stackLabel: String, description: String) -> Unit
) {
    var name by remember(project.id) { mutableStateOf("${project.name} Blueprint") }
    var stack by remember(project.id) { mutableStateOf(project.templateType.ifBlank { "CUSTOM" }) }
    var description by remember(project.id) { mutableStateOf("Reusable folder structure and initial files captured from ${project.name}.") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Workspace as Boilerplate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Captures every folder and file inside '${project.name}' into a reusable stack template (auto-converting project name occurrences into {{PROJECT_NAME}}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Template Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("capture_template_name_input")
                )
                OutlinedTextField(
                    value = stack,
                    onValueChange = { stack = it },
                    label = { Text("Stack Tag (e.g. PYTHON_FASTAPI, WEB_STACK)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCapture(name, stack, description) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_capture_template_button")
            ) {
                Text("Save Blueprint")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun LaunchProjectFromTemplateDialog(
    template: ParsedBoilerplateTemplate,
    onDismiss: () -> Unit,
    onLaunch: (name: String, description: String) -> Unit
) {
    var projectName by remember(template.entity.id) { mutableStateOf("") }
    var description by remember(template.entity.id) { mutableStateOf(template.entity.description) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Scaffold from ${template.entity.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Creates a new isolated workspace with ${template.folders.size} folder(s) and ${template.files.size} configured starter file(s) from the ${template.entity.stackLabel} stack.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("New Project Name") },
                    placeholder = { Text("e.g. Payments Microservice") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("launch_template_project_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onLaunch(projectName, description) },
                enabled = projectName.isNotBlank(),
                modifier = Modifier.testTag("confirm_launch_template_button")
            ) {
                Text("Create Project")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun LedgerArchivePruneDialog(
    metrics: LedgerStorageMetrics,
    onDismiss: () -> Unit,
    onArchiveOnly: () -> Unit,
    onArchiveAndPrune: (keepLatestCount: Int) -> Unit
) {
    var keepCount by remember { mutableIntStateOf(50) }
    val retentionOptions = listOf(25, 50, 100, 250)
    val willPrune = (metrics.totalEntries - keepCount).coerceAtLeast(0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Archive, contentDescription = null, tint = ElectricCyan)
                Text("Archive & Prune Audit Ledger")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Exports historical blocks into a tamper-evident .zip archive (ledger_archive.json + SHA-256 receipt) via Android's document picker, then re-anchors the remaining chain onto a verified Sequence #1 LEDGER_CHECKPOINT block.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                        .padding(10.dp)
                ) {
                    Text(
                        "Current ledger: ${metrics.totalEntries} blocks (~${(metrics.estimatedBytes / 1024L).coerceAtLeast(1L)} KB)\n" +
                            "Will archive & prune: $willPrune older block(s) · Retain newest $keepCount block(s)",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = ElectricCyan
                    )
                }
                Text("Retention Window (keep newest blocks)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    retentionOptions.forEach { count ->
                        FilterChip(
                            selected = keepCount == count,
                            onClick = { keepCount = count },
                            label = { Text("Keep $count", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onArchiveAndPrune(keepCount)
                    onDismiss()
                },
                enabled = metrics.totalEntries > 0,
                modifier = Modifier.testTag("confirm_archive_prune_ledger_button")
            ) {
                Text("Export ZIP & Prune")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        onArchiveOnly()
                        onDismiss()
                    },
                    enabled = metrics.totalEntries > 0
                ) {
                    Text("Archive Only")
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun LedgerSecureWipeDialog(
    metrics: LedgerStorageMetrics,
    onDismiss: () -> Unit,
    onArchiveThenWipe: (clearSecurityLogs: Boolean, clearAiTraces: Boolean) -> Unit,
    onDirectWipe: (clearSecurityLogs: Boolean, clearAiTraces: Boolean) -> Unit
) {
    var clearSecurityLogs by remember { mutableStateOf(false) }
    var clearAiTraces by remember { mutableStateOf(false) }
    var confirmPhrase by remember { mutableStateOf("") }
    val phraseValid = confirmPhrase.trim().equals("WIPE", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = CrimsonLock)
                Text("Securely Wipe Audit Ledger")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Clears all ${metrics.totalEntries} historical blocks from the local Room Cryptographic Audit Ledger and seals a fresh Sequence #1 genesis checkpoint referencing the prior head hash.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = clearSecurityLogs, onCheckedChange = { clearSecurityLogs = it })
                    Text("Also clear Zero-Trust Security Event Log", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = clearAiTraces, onCheckedChange = { clearAiTraces = it })
                    Text("Also clear AI Thinking & Tool Trace History", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = confirmPhrase,
                    onValueChange = { confirmPhrase = it },
                    label = { Text("Type WIPE to enable direct wipe without archive") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("secure_wipe_confirm_input")
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        onArchiveThenWipe(clearSecurityLogs, clearAiTraces)
                        onDismiss()
                    },
                    enabled = metrics.totalEntries > 0,
                    modifier = Modifier.testTag("archive_then_wipe_ledger_button")
                ) {
                    Text("Archive ZIP & Wipe")
                }
                Button(
                    onClick = {
                        onDirectWipe(clearSecurityLogs, clearAiTraces)
                        onDismiss()
                    },
                    enabled = phraseValid,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLock),
                    modifier = Modifier.testTag("confirm_direct_wipe_ledger_button")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Wipe Now")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun FactoryResetProductionDialog(
    onDismiss: () -> Unit,
    onConfirmReset: () -> Unit
) {
    var confirmPhrase by remember { mutableStateOf("") }
    val valid = confirmPhrase.trim().equals("RESET", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = CrimsonLock)
                Text("Reset to Clean Production Slate")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Clears all test workspaces, temporary logs, AI traces, demo records, and stored Git/platform credentials, then immediately re-runs zero-touch auto-setup (Air-Gap ON, 6h backup schedule preserved, fresh SHA-256 genesis ledger).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = confirmPhrase,
                    onValueChange = { confirmPhrase = it },
                    label = { Text("Type RESET to confirm clean factory reset") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("factory_reset_confirm_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmReset()
                    onDismiss()
                },
                enabled = valid,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonLock),
                modifier = Modifier.testTag("confirm_factory_reset_button")
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.size(4.dp))
                Text("Reset Now")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

