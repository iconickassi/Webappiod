package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.data.local.SecurityAuditEntity
import com.example.data.local.WorkspaceSnapshotEntity
import com.example.data.preferences.LlmProviderType
import com.example.data.preferences.SovereignSettings
import com.example.ui.components.SovereignCard
import com.example.ui.components.StatusBeaconPill
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ZeroTrustScreen(
    settings: SovereignSettings,
    snapshots: List<WorkspaceSnapshotEntity>,
    auditLogs: List<SecurityAuditEntity>,
    discoveredModels: List<String>,
    discoveryStatus: String?,
    onSetAirGap: (Boolean) -> Unit,
    onSetAllowLanLlm: (Boolean) -> Unit,
    onSaveLlmConfig: (LlmProviderType, String, String, String, String) -> Unit,
    onDiscoverModels: () -> Unit,
    onUpdateEditorPrefs: (Int, Boolean, Boolean) -> Unit,
    onRestoreSnapshot: (Long) -> Unit,
    onImportFile: () -> Unit,
    onExportZip: () -> Unit,
    onClearAuditLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedProvider by remember(settings.llmProvider) { mutableStateOf(settings.llmProvider) }
    var endpointUrl by remember(settings.llmEndpointUrl) { mutableStateOf(settings.llmEndpointUrl) }
    var modelName by remember(settings.llmModelName) { mutableStateOf(settings.llmModelName) }
    var bearerToken by remember(settings.llmBearerToken) { mutableStateOf(settings.llmBearerToken) }
    var allowlist by remember(settings.hostAllowlist) { mutableStateOf(settings.hostAllowlist) }
    var fontSlider by remember(settings.editorFontSizeSp) { mutableFloatStateOf(settings.editorFontSizeSp.toFloat()) }
    var auditFilter by remember { mutableStateOf("ALL") }

    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val filteredLogs = remember(auditLogs, auditFilter) {
        if (auditFilter == "ALL") auditLogs else auditLogs.filter { it.verdict == auditFilter }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Master Air-Gap Sovereign Lock
            item {
                SovereignCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (settings.airGapEnforced) SovereignEmerald.copy(alpha = 0.6f) else ElectricCyan.copy(alpha = 0.5f)
                ) {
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
                                Icons.Default.Shield,
                                contentDescription = null,
                                tint = if (settings.airGapEnforced) SovereignEmerald else ElectricCyan,
                                modifier = Modifier.size(26.dp)
                            )
                            Column {
                                Text("Zero-Trust Sovereignty Vault", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Zero third-party clouds · Zero AI siphoning · Zero telemetry",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusBeaconPill(
                            label = if (settings.airGapEnforced) "AIR-GAPPED" else "LOCAL ALLOWLIST",
                            accentColor = if (settings.airGapEnforced) SovereignEmerald else ElectricCyan
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Master Air-Gap Egress Lock", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "When ON, 100% of outbound network traffic is hard-blocked. Turn OFF only to bridge to local Ollama / llama.cpp on localhost or allowlisted LAN.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.airGapEnforced,
                            onCheckedChange = onSetAirGap,
                            modifier = Modifier.testTag("air_gap_master_switch")
                        )
                    }
                }
            }

            // Local Self-Hosted LLM Bridge Configuration
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Lan, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                        Text("Local Autonomous AI Runtime", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LlmProviderType.entries.forEach { provider ->
                            FilterChip(
                                selected = selectedProvider == provider,
                                onClick = {
                                    selectedProvider = provider
                                    if (provider == LlmProviderType.OLLAMA_LOCAL && endpointUrl.isBlank()) {
                                        endpointUrl = "http://127.0.0.1:11434"
                                    } else if (provider == LlmProviderType.OPENAI_COMPATIBLE_LOCAL && endpointUrl.contains("11434")) {
                                        endpointUrl = "http://127.0.0.1:8080"
                                    }
                                },
                                label = { Text(provider.displayName, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        selectedProvider.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (selectedProvider != LlmProviderType.ON_DEVICE_AUTONOMOUS) {
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = endpointUrl,
                            onValueChange = { endpointUrl = it },
                            label = { Text("Local Endpoint URL (Termux / LAN)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("llm_endpoint_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = modelName,
                            onValueChange = { modelName = it },
                            label = { Text("Model Tag (e.g. qwen2.5-coder:7b)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = allowlist,
                            onValueChange = { allowlist = it },
                            label = { Text("Zero-Trust Host Allowlist (CSV)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = bearerToken,
                            onValueChange = { bearerToken = it },
                            label = { Text("Optional Local Auth Token") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Permit Private LAN IPs (192.168.x / 10.x)", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = settings.allowLanLlm, onCheckedChange = onSetAllowLanLlm)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                onSaveLlmConfig(selectedProvider, endpointUrl, modelName, bearerToken, allowlist)
                            },
                            modifier = Modifier.testTag("save_llm_policy_button")
                        ) {
                            Text("Save Policy")
                        }
                        if (selectedProvider != LlmProviderType.ON_DEVICE_AUTONOMOUS) {
                            OutlinedButton(
                                onClick = {
                                    onSaveLlmConfig(selectedProvider, endpointUrl, modelName, bearerToken, allowlist)
                                    onDiscoverModels()
                                },
                                modifier = Modifier.testTag("discover_models_button")
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Probe Models")
                            }
                        }
                    }

                    discoveryStatus?.let { status ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (status.startsWith("ZERO-TRUST BLOCK")) CrimsonLock else ElectricCyan
                        )
                    }

                    if (discoveredModels.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            discoveredModels.forEach { m ->
                                FilterChip(
                                    selected = modelName == m,
                                    onClick = { modelName = m },
                                    label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }

            // Editor Ergonomics & SAF Portability
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = SovereignEmerald, modifier = Modifier.size(20.dp))
                        Text("Samsung Display & Zero-Permission Portability", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Editor Font Size: ${fontSlider.toInt()}sp",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = fontSlider,
                        onValueChange = { fontSlider = it },
                        onValueChangeFinished = {
                            onUpdateEditorPrefs(fontSlider.toInt(), settings.wordWrap, settings.autoApplyAgentPatches)
                        },
                        valueRange = 10f..20f,
                        steps = 9
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Soft Word Wrap in Code Editor", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.wordWrap,
                            onCheckedChange = { wrap ->
                                onUpdateEditorPrefs(fontSlider.toInt(), wrap, settings.autoApplyAgentPatches)
                            }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onImportFile,
                            modifier = Modifier.weight(1f).testTag("import_file_saf_button")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Import File")
                        }
                        Button(
                            onClick = onExportZip,
                            modifier = Modifier.weight(1f).testTag("export_zip_saf_button")
                        ) {
                            Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Export ZIP")
                        }
                    }
                }
            }

            // Local Cryptographic Snapshots (Git-Free Version Control)
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, tint = AmberSignal, modifier = Modifier.size(20.dp))
                        Text("Local SHA-256 Snapshots (${snapshots.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (snapshots.isEmpty()) {
                        Text(
                            "No snapshots recorded yet. Tap Snapshot in the Workspace toolbar to seal a restore point.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            snapshots.take(8).forEach { snap ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .background(MaterialTheme.colorScheme.background)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(snap.message, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(
                                            text = "${snap.commitHash} · ${snap.fileCount} files · ${timeFormat.format(Date(snap.createdAt))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onRestoreSnapshot(snap.id) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Restore", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Zero-Trust Cryptographic Audit Ledger
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "ZERO-TRUST AUDIT LEDGER (${filteredLogs.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("ALL", "DENY", "ALLOW").forEach { f ->
                            FilterChip(
                                selected = auditFilter == f,
                                onClick = { auditFilter = f },
                                label = { Text(f, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        IconButton(onClick = onClearAuditLogs, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear audit logs", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            items(filteredLogs.take(40), key = { it.id }) { log ->
                val badgeColor = when (log.verdict) {
                    "DENY" -> CrimsonLock
                    "ALLOW" -> SovereignEmerald
                    else -> ElectricCyan
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(BorderStroke(1.dp, badgeColor.copy(alpha = 0.3f)), MaterialTheme.shapes.small)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = log.verdict,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "[${log.category}] ${log.actor} -> ${log.target}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${timeFormat.format(Date(log.timestamp))} · ${log.details}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
