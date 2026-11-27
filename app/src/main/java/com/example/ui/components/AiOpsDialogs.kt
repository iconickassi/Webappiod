package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ConnectedPlatformEntity
import com.example.data.local.GitHubAccountEntity
import com.example.engine.integrations.OpsStageRecord
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald

@Composable
fun OpsStageTimeline(
    stages: List<OpsStageRecord>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        stages.forEach { stage ->
            val tint = when (stage.status) {
                "PASS" -> SovereignEmerald
                "PENDING_APPROVAL" -> AmberSignal
                "BLOCKED" -> AmberSignal
                "FAILED" -> CrimsonLock
                else -> ElectricCyan
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.background)
                    .border(1.dp, tint.copy(alpha = 0.35f), MaterialTheme.shapes.small)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = stage.status,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = tint
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${stage.name} · ${stage.agent}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stage.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun ConnectedPlatformEditorDialog(
    accountId: Long,
    existing: ConnectedPlatformEntity?,
    activeProjectId: Long? = null,
    activeProjectName: String? = null,
    onDismiss: () -> Unit,
    onSave: (ConnectedPlatformEntity) -> Unit
) {
    val platformTypes = listOf("GITHUB_ACTIONS", "VERCEL", "NETLIFY", "CLOUDFLARE", "GITLAB", "CUSTOM_WEBHOOK")
    val environments = listOf("production", "staging", "preview")

    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var platformType by remember(existing) { mutableStateOf(existing?.platformType ?: "CUSTOM_WEBHOOK") }
    var endpointUrl by remember(existing) { mutableStateOf(existing?.endpointUrl ?: "") }
    var apiToken by remember(existing) { mutableStateOf(existing?.apiToken ?: "") }
    var targetId by remember(existing) { mutableStateOf(existing?.targetIdentifier ?: "") }
    var env by remember(existing) { mutableStateOf(existing?.environmentLabel ?: "production") }
    var enabled by remember(existing) { mutableStateOf(existing?.enabled ?: false) }
    var autoDeploy by remember(existing) { mutableStateOf(existing?.autoDeployOnPush ?: false) }
    var dedicatedToProject by remember(existing) {
        mutableStateOf(existing?.assignedProjectId != null || (existing == null && activeProjectId != null))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Connect DevOps Platform" else "Configure ${existing.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Platform Type", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    platformTypes.forEach { t ->
                        FilterChip(
                            selected = platformType == t,
                            onClick = {
                                platformType = t
                                if (name.isBlank()) {
                                    name = when (t) {
                                        "GITHUB_ACTIONS" -> "GitHub Actions CI/CD"
                                        "VERCEL" -> "Vercel Production"
                                        "NETLIFY" -> "Netlify Site Hook"
                                        "CLOUDFLARE" -> "Cloudflare Pages"
                                        "GITLAB" -> "GitLab CI Pipeline"
                                        else -> "Self-Hosted CI Hook"
                                    }
                                }
                                if (t == "GITHUB_ACTIONS" && endpointUrl.isBlank()) {
                                    endpointUrl = "https://api.github.com"
                                }
                            },
                            label = { Text(t.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Connector Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("platform_name_input")
                )

                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = {
                        Text(
                            if (platformType == "GITHUB_ACTIONS") "GitHub API Base (https://api.github.com)"
                            else "HTTPS Deploy Hook / API URL"
                        )
                    },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("platform_url_input")
                )

                OutlinedTextField(
                    value = targetId,
                    onValueChange = { targetId = it },
                    label = {
                        Text(
                            if (platformType == "GITHUB_ACTIONS") "Workflow File (e.g. aegis-ci.yml)"
                            else "Project / Site / Target ID (optional)"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (platformType != "GITHUB_ACTIONS") {
                    OutlinedTextField(
                        value = apiToken,
                        onValueChange = { apiToken = it },
                        label = { Text("Optional Bearer / API Token (stored locally)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text("Environment", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    environments.forEach { e ->
                        FilterChip(
                            selected = env == e,
                            onClick = { env = e },
                            label = { Text(e.uppercase(), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (activeProjectId != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dedicate to Project Only", style = MaterialTheme.typography.bodySmall)
                            Text(
                                if (dedicatedToProject) "Scoped strictly to '${activeProjectName ?: "Active Project"}'"
                                else "Available to all projects in this workspace",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = dedicatedToProject, onCheckedChange = { dedicatedToProject = it })
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Connector (Zero-Trust Opt-In)", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "OFF by default until you explicitly authorize this platform.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Deploy on Full CI/CD Release", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = autoDeploy, onCheckedChange = { autoDeploy = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim().ifBlank { platformType.replace('_', ' ') }
                    val scopedProjectId = if (dedicatedToProject) {
                        existing?.assignedProjectId ?: activeProjectId
                    } else null
                    val entity = (existing ?: ConnectedPlatformEntity(
                        accountId = accountId,
                        assignedProjectId = scopedProjectId,
                        name = cleanName,
                        platformType = platformType,
                        endpointUrl = endpointUrl.trim()
                    )).copy(
                        accountId = accountId,
                        assignedProjectId = scopedProjectId,
                        name = cleanName,
                        platformType = platformType,
                        endpointUrl = endpointUrl.trim(),
                        apiToken = apiToken.trim(),
                        targetIdentifier = targetId.trim(),
                        environmentLabel = env,
                        enabled = enabled,
                        autoDeployOnPush = autoDeploy
                    )
                    onSave(entity)
                    onDismiss()
                },
                modifier = Modifier.testTag("save_platform_button")
            ) {
                Text("Save Connector")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun GitHubAccountEditorDialog(
    enterpriseAccountId: Long,
    existing: GitHubAccountEntity?,
    onDismiss: () -> Unit,
    onSave: (GitHubAccountEntity) -> Unit
) {
    var label by remember(existing) { mutableStateOf(existing?.label ?: "") }
    var username by remember(existing) { mutableStateOf(existing?.username ?: "") }
    var defaultOwner by remember(existing) { mutableStateOf(existing?.defaultOwner ?: "") }
    var pat by remember(existing) { mutableStateOf(existing?.personalAccessToken ?: "") }
    var allowEgress by remember(existing) { mutableStateOf(existing?.allowEgress ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add GitHub Account" else "Edit '${existing.label}'") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Add as many isolated GitHub identities as you need (Personal, Work, Client A, Org Prod, etc.). Assign each project its own dedicated account — agents never mix tokens across projects.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Account Label (e.g. Personal, Client Alpha, Org Prod)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("github_account_label_input")
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("GitHub Username / Handle (optional)") },
                    placeholder = { Text("octocat") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("github_account_username_input")
                )

                OutlinedTextField(
                    value = defaultOwner,
                    onValueChange = { defaultOwner = it },
                    label = { Text("Default Org / Owner Namespace (optional)") },
                    placeholder = { Text("my-org-or-user") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = pat,
                    onValueChange = { pat = it },
                    label = { Text("Personal Access Token (stored strictly locally)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("github_account_pat_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Authorize TLS Egress to api.github.com", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "OFF by default. Master Air-Gap still overrides this when ON.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = allowEgress,
                        onCheckedChange = { allowEgress = it },
                        modifier = Modifier.testTag("github_account_egress_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanLabel = label.trim().ifBlank {
                        username.trim().ifBlank { "GitHub Account" }
                    }
                    val entity = (existing ?: GitHubAccountEntity(
                        enterpriseAccountId = enterpriseAccountId,
                        label = cleanLabel,
                        personalAccessToken = pat.trim()
                    )).copy(
                        enterpriseAccountId = enterpriseAccountId,
                        label = cleanLabel,
                        username = username.trim().removePrefix("@"),
                        defaultOwner = defaultOwner.trim().removePrefix("@"),
                        personalAccessToken = pat.trim(),
                        allowEgress = allowEgress
                    )
                    onSave(entity)
                    onDismiss()
                },
                enabled = pat.isNotBlank() || label.isNotBlank(),
                modifier = Modifier.testTag("save_github_account_button")
            ) {
                Text("Save Account")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

