package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.repository.ParsedBoilerplateTemplate
import com.example.ui.theme.DiffAddBg
import com.example.ui.theme.DiffAddInk
import com.example.ui.theme.DiffDelBg
import com.example.ui.theme.DiffDelInk
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun SovereignCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(0.75.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            content = content
        )
    }
}

@Composable
fun StatusBeaconPill(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(accentColor.copy(alpha = 0.11f))
            .border(0.75.dp, accentColor.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp
        )
    }
}

@Composable
fun DiffPreviewBlock(
    diffLines: List<String>,
    modifier: Modifier = Modifier
) {
    val hScroll = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
            .horizontalScroll(hScroll)
            .padding(vertical = 8.dp)
    ) {
        diffLines.forEach { line ->
            val bg = when {
                line.startsWith("+") -> DiffAddBg
                line.startsWith("-") -> DiffDelBg
                else -> Color.Transparent
            }
            val fg = when {
                line.startsWith("+") -> DiffAddInk
                line.startsWith("-") -> DiffDelInk
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(
                text = line,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = fg,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bg)
                    .padding(horizontal = 10.dp, vertical = 1.dp)
            )
        }
    }
}

/**
 * Air-gapped local WebView sandbox for live HTML/CSS/JS preview.
 * Blocks file:// access, content:// access, and external navigation requests.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SandboxedWebPreview(
    htmlContent: String,
    airGapEnforced: Boolean,
    onConsoleLog: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium),
        factory = { context ->
            WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkLoads = airGapEnforced
                    cacheMode = WebSettings.LOAD_NO_CACHE
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        // Zero-Trust: block all external navigation inside sandboxed preview
                        onConsoleLog("[Zero-Trust] Blocked external navigation: ${request?.url}")
                        return true
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                        consoleMessage?.let {
                            onConsoleLog("[${it.messageLevel()}] ${it.message()} (L${it.lineNumber()})")
                        }
                        return true
                    }
                }
                loadDataWithBaseURL("https://aegis.local/", htmlContent, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            webView.settings.blockNetworkLoads = airGapEnforced
            if (webView.tag != htmlContent) {
                webView.tag = htmlContent
                webView.loadDataWithBaseURL("https://aegis.local/", htmlContent, "text/html", "UTF-8", null)
            }
        }
    )
}

@Composable
fun NewProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, templateType: String) -> Unit,
    onCreateContainerized: ((name: String, description: String, templateType: String, category: String, containerProfile: String, vibeMode: String) -> Unit)? = null,
    boilerplateTemplates: List<ParsedBoilerplateTemplate> = emptyList(),
    onCreateFromTemplate: ((name: String, description: String, templateId: Long, category: String, containerProfile: String, vibeMode: String) -> Unit)? = null
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var template by remember { mutableStateOf("WEB_APP") }
    var selectedBoilerplateId by remember { mutableStateOf<Long?>(null) }
    var category by remember { mutableStateOf("WEB_APP") }
    var containerProfile by remember { mutableStateOf("STRICT_SANDBOX") }
    var vibeMode by remember { mutableStateOf("VIBE_BUILDER") }

    val templates = listOf(
        "WEB_APP" to "Web App",
        "KOTLIN_ANDROID" to "Kotlin Core",
        "PYTHON_AGENT" to "Python",
        "BLANK" to "Blank"
    )
    val categories = listOf(
        "WEB_APP" to "Web App",
        "MOBILE_ANDROID" to "Android",
        "AI_ML" to "AI / ML",
        "BACKEND_API" to "Backend API",
        "DEVOPS_INFRA" to "DevOps",
        "CLIENT_WORK" to "Client Work",
        "RESEARCH" to "Research"
    )
    val containers = listOf(
        "STRICT_SANDBOX" to "Strict Sandbox",
        "AIR_GAPPED_VAULT" to "Air-Gapped Vault",
        "DEV_CONTAINER" to "Dev Container",
        "STAGING_ISOLATED" to "Isolated Staging"
    )
    val vibes = listOf(
        "VIBE_BUILDER" to "Vibe Builder",
        "PRODUCTION_ENGINEER" to "Prod Engineer",
        "ARCHITECT_DEEP" to "Deep Architect",
        "RAPID_PROTOTYPE" to "Rapid Prototype",
        "SECURITY_HARDEN" to "Security Harden"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Containerized Workspace") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Workspace Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_project_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (boilerplateTemplates.isNotEmpty() && onCreateFromTemplate != null) {
                    Text("Saved Stack Boilerplate Blueprints", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        boilerplateTemplates.forEach { bp ->
                            val isSelected = selectedBoilerplateId == bp.entity.id
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedBoilerplateId = if (isSelected) null else bp.entity.id
                                    if (!isSelected) {
                                        category = bp.entity.defaultCategory
                                        containerProfile = bp.entity.defaultContainerProfile
                                        vibeMode = bp.entity.defaultVibeMode
                                    }
                                },
                                label = { Text(bp.entity.name, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("new_project_boilerplate_${bp.entity.id}")
                            )
                        }
                    }
                    boilerplateTemplates.find { it.entity.id == selectedBoilerplateId }?.let { chosen ->
                        Text(
                            "${chosen.entity.stackLabel} · ${chosen.folders.size} folder(s) · ${chosen.files.size} starter file(s)",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = ElectricCyan
                        )
                    }
                }
                Text("Quick Starter", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    templates.forEach { (id, label) ->
                        FilterChip(
                            selected = selectedBoilerplateId == null && template == id,
                            onClick = {
                                selectedBoilerplateId = null
                                template = id
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Project Category", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { (id, label) ->
                        FilterChip(
                            selected = category == id,
                            onClick = { category = id },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Container Isolation Profile", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    containers.forEach { (id, label) ->
                        FilterChip(
                            selected = containerProfile == id,
                            onClick = { containerProfile = id },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("AI Vibe Mode", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    vibes.forEach { (id, label) ->
                        FilterChip(
                            selected = vibeMode == id,
                            onClick = { vibeMode = id },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        val bpId = selectedBoilerplateId
                        when {
                            bpId != null && onCreateFromTemplate != null -> {
                                onCreateFromTemplate(name, description, bpId, category, containerProfile, vibeMode)
                            }
                            onCreateContainerized != null -> {
                                onCreateContainerized(name, description, template, category, containerProfile, vibeMode)
                            }
                            else -> {
                                onCreate(name, description, template)
                            }
                        }
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("confirm_new_project_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun NewFileDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var path by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Local File") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Relative path inside workspace sandbox (e.g. src/Utils.kt or dashboard.html).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = { Text("File Path") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_file_path_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (path.isNotBlank()) {
                        onCreate(path)
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("confirm_new_file_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CreateSnapshotDialog(
    onDismiss: () -> Unit,
    onCommit: (String) -> Unit
) {
    var message by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Seal Local SHA-256 Snapshot") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Creates a local cryptographic restore point stored exclusively in your device's Room database.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Commit Message") },
                    placeholder = { Text("e.g. Hardened CSP & added vault tests") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("snapshot_message_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCommit(message.ifBlank { "Manual local snapshot" })
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_snapshot_button")
            ) {
                Text("Commit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
