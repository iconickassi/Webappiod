package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.preferences.SovereignSettings
import com.example.engine.ai.AgentPatch
import com.example.engine.ai.ParsedAgentRun
import com.example.ui.components.DiffPreviewBlock
import com.example.ui.components.SovereignCard
import com.example.ui.components.StatusBeaconPill
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SovereignEmerald

@Composable
fun AgentScreen(
    projectName: String,
    activeFilePath: String?,
    settings: SovereignSettings,
    runs: List<ParsedAgentRun>,
    isRunning: Boolean,
    onRunTask: (String) -> Unit,
    onApplyPatches: (Long, List<AgentPatch>) -> Unit,
    onRevertPatches: (Long, List<AgentPatch>) -> Unit,
    onToggleAutoApply: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var prompt by remember { mutableStateOf("") }

    val quickMissions = listOf(
        "Security Audit" to "Audit all workspace files for zero-trust security, CSP headers, and secret leaks",
        "Write Unit Tests" to "Generate local unit verification tests for this workspace",
        "Refactor & Format" to "Fix, format, and refactor active file with zero-trust safe defaults",
        "Build Web Tool" to "Build a sovereign offline encrypted scratchpad web tool",
        "Kotlin Module" to "Create a Kotlin SHA-256 verification engine module"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Card
            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Memory,
                            contentDescription = null,
                            tint = SovereignEmerald,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                "Autonomous Sovereign Agent",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Workspace: $projectName · Active: ${activeFilePath ?: "none"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusBeaconPill(
                        label = if (settings.airGapEnforced) "AIR-GAPPED" else "LOCAL LLM",
                        accentColor = if (settings.airGapEnforced) SovereignEmerald else ElectricCyan
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (settings.airGapEnforced) {
                                "Engine: On-Device Sovereign Autonomous Synthesis"
                            } else {
                                "Engine: ${settings.llmProvider.displayName} (${settings.llmModelName})"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan
                        )
                        Text(
                            text = "Auto-apply verified patches (always creates SHA-256 rollback snapshot)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoApplyAgentPatches,
                        onCheckedChange = onToggleAutoApply,
                        modifier = Modifier.testTag("agent_auto_apply_switch")
                    )
                }
            }

            // Quick Mission Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickMissions.forEach { (label, fullPrompt) ->
                    FilterChip(
                        selected = false,
                        onClick = { prompt = fullPrompt },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = SovereignEmerald,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    )
                }
            }

            // Autonomous Run History & Diffs
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (runs.isEmpty()) {
                    item {
                        SovereignCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Security,
                                    contentDescription = null,
                                    tint = SovereignEmerald,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text("No autonomous missions yet", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Pick a mission above or describe a feature, security audit, test suite, or refactor. Every run executes locally with zero cloud tracking.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(runs, key = { it.entity.id }) { run ->
                        AgentRunCard(
                            run = run,
                            onApply = { onApplyPatches(run.entity.id, run.patches) },
                            onRevert = { onRevertPatches(run.entity.id, run.patches) }
                        )
                    }
                }
            }

            // Prompt Composer Bar
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        placeholder = { Text("Instruct autonomous agent (e.g. Build offline cipher tool)...") },
                        maxLines = 3,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("agent_prompt_input")
                    )
                    Button(
                        onClick = {
                            if (prompt.isNotBlank()) {
                                onRunTask(prompt)
                                prompt = ""
                            }
                        },
                        enabled = prompt.isNotBlank() && !isRunning,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        modifier = Modifier.testTag("agent_run_button")
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.cd_send_agent_prompt),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentRunCard(
    run: ParsedAgentRun,
    onApply: () -> Unit,
    onRevert: () -> Unit
) {
    var showDiffs by remember { mutableStateOf(true) }
    val statusColor = when (run.entity.status) {
        "APPLIED" -> SovereignEmerald
        "REVERTED" -> AmberSignal
        "FAILED" -> CrimsonLock
        else -> ElectricCyan
    }

    SovereignCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = run.entity.providerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan,
                modifier = Modifier.weight(1f)
            )
            StatusBeaconPill(label = run.entity.status, accentColor = statusColor)
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = run.entity.prompt,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(Modifier.height(8.dp))
        // Multi-step Autonomous Execution Plan
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            run.planSteps.forEachIndexed { i, step ->
                Text(
                    text = "${i + 1}. $step",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = run.entity.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (run.patches.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDiffs = !showDiffs }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PROPOSED PATCHES (${run.patches.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = SovereignEmerald,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    if (showDiffs) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Toggle patch diffs",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = showDiffs) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    run.patches.forEach { patch ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = patch.action,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (patch.action == "CREATE") SovereignEmerald else ElectricCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = patch.relativePath,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = patch.rationale,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            DiffPreviewBlock(diffLines = patch.diffLines)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (run.entity.status != "APPLIED") {
                    Button(
                        onClick = onApply,
                        modifier = Modifier.testTag("apply_patch_button_${run.entity.id}")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Apply to Sandbox")
                    }
                } else {
                    OutlinedButton(
                        onClick = onRevert,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberSignal),
                        modifier = Modifier.testTag("revert_patch_button_${run.entity.id}")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Revert Patches")
                    }
                }
            }
        }
    }
}
