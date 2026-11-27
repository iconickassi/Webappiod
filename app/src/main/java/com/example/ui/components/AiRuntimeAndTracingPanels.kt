package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.local.AiTraceEventEntity
import com.example.data.local.BackupExportRecordEntity
import com.example.data.local.LocalRuntimeAssetEntity
import com.example.data.preferences.ReasoningEffortLevel
import com.example.data.preferences.SovereignSettings
import com.example.engine.ai.DetectedGgufModel
import com.example.engine.ai.GgufScanResult
import com.example.engine.ai.LocalRuntimeAssetManager
import com.example.engine.ai.ModelSwitchEvent
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AiEngineAndUploadPanel(
    settings: SovereignSettings,
    runtimeAssets: List<LocalRuntimeAssetEntity>,
    ggufScanResult: GgufScanResult?,
    detectedGgufModels: List<DetectedGgufModel>,
    activeBridgeModel: DetectedGgufModel?,
    modelSwitchHistory: List<ModelSwitchEvent>,
    isScanningGgufFolder: Boolean,
    isRuntimeBusy: Boolean,
    onPickGgufFolder: () -> Unit,
    onRescanGgufFolder: () -> Unit,
    onSelectGgufModel: (DetectedGgufModel) -> Unit,
    onToggleGgufAutoSwitch: (Boolean) -> Unit,
    onUploadLocalRuntimeFiles: () -> Unit,
    onActivateRuntimeAsset: (LocalRuntimeAssetEntity) -> Unit,
    onDeleteRuntimeAsset: (Long) -> Unit,
    onSaveHeavyAiControls: (
        masterSystemPrompt: String,
        temperature: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float,
        contextWindowTokens: Int,
        maxOutputTokens: Int,
        gpuOffloadLayers: Int,
        cpuThreads: Int,
        deterministicSeed: Int,
        fullThinkingEnabled: Boolean,
        reasoningEffort: ReasoningEffortLevel
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var masterPrompt by remember(settings.masterSystemPrompt) { mutableStateOf(settings.masterSystemPrompt) }
    var temperature by remember(settings.temperature) { mutableFloatStateOf(settings.temperature) }
    var topP by remember(settings.topP) { mutableFloatStateOf(settings.topP) }
    var topK by remember(settings.topK) { mutableFloatStateOf(settings.topK.toFloat()) }
    var repeatPenalty by remember(settings.repeatPenalty) { mutableFloatStateOf(settings.repeatPenalty) }
    var contextWindow by remember(settings.contextWindowTokens) { mutableIntStateOf(settings.contextWindowTokens) }
    var maxOutTokens by remember(settings.maxOutputTokens) { mutableFloatStateOf(settings.maxOutputTokens.toFloat()) }
    var gpuLayers by remember(settings.gpuOffloadLayers) { mutableFloatStateOf(settings.gpuOffloadLayers.toFloat()) }
    var cpuThreads by remember(settings.cpuThreads) { mutableFloatStateOf(settings.cpuThreads.toFloat()) }
    var seedText by remember(settings.deterministicSeed) { mutableStateOf(settings.deterministicSeed.toString()) }
    var fullThinking by remember(settings.fullThinkingEnabled) { mutableStateOf(settings.fullThinkingEnabled) }
    var reasoningEffort by remember(settings.reasoningEffort) { mutableStateOf(settings.reasoningEffort) }
    var expandedScriptId by remember { mutableStateOf<Long?>(null) }
    val switchTimeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 0. Local .gguf Folder Scanner & Live Model-Switching Bridge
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
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = SovereignEmerald)
                    Text("Local .gguf Folder Scanner & Model Bridge", style = MaterialTheme.typography.titleMedium)
                }
                if (activeBridgeModel != null) {
                    StatusBeaconPill(activeBridgeModel.modelSlug.take(16), SovereignEmerald)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Bind any local folder on your Samsung device (zero storage permissions — Android SAF). " +
                    "Aegis verifies GGUF magic headers, spec version (v1–v3), tensor counts, and metadata KVs, then exposes verified models to the local LLM engine for live switching during agent runs (or via @model:<slug>).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            // Folder Binding & Scan Controls
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Watched Local .gguf Directory (+ App Vault)", style = MaterialTheme.typography.labelMedium)
                    Text(
                        settings.ggufFolderLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricCyan,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onPickGgufFolder,
                            enabled = !isScanningGgufFolder,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("pick_gguf_folder_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Choose Folder", style = MaterialTheme.typography.labelMedium)
                        }
                        Button(
                            onClick = onRescanGgufFolder,
                            enabled = !isScanningGgufFolder,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("rescan_gguf_folder_button")
                        ) {
                            if (isScanningGgufFolder) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.size(6.dp))
                            Text(if (isScanningGgufFolder) "Validating..." else "Scan & Validate", style = MaterialTheme.typography.labelMedium)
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Switch Model During Agent Execution", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Automatically routes coding, deep architecture/security, and rapid prototype tasks to the best verified .gguf in your folder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.ggufAutoSwitchDuringAgent,
                    onCheckedChange = onToggleGgufAutoSwitch,
                    modifier = Modifier.testTag("gguf_auto_switch_toggle")
                )
            }

            ggufScanResult?.let { scan ->
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    StatusBeaconPill("${scan.validCount} VERIFIED", SovereignEmerald)
                    if (scan.invalidCount > 0) {
                        StatusBeaconPill("${scan.invalidCount} REJECTED", CrimsonLock)
                    }
                    Text(
                        "Last scan ${switchTimeFmt.format(Date(scan.scannedAtMs))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (scan.error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        scan.error,
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonLock
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            if (detectedGgufModels.isEmpty()) {
                Text(
                    "No .gguf files detected in '${settings.ggufFolderLabel}' yet. Choose a folder containing .gguf weights or upload a .gguf file below.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    detectedGgufModels.forEach { model ->
                        val isSelected = activeBridgeModel?.id == model.id && model.isValid
                        val borderColor = when {
                            !model.isValid -> CrimsonLock.copy(alpha = 0.6f)
                            isSelected -> SovereignEmerald
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            if (model.isValid) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = if (model.isValid) SovereignEmerald else CrimsonLock,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            model.fileName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    StatusBeaconPill(
                                        label = if (isSelected) "ACTIVE BRIDGE" else model.status.badge,
                                        accentColor = when {
                                            !model.isValid -> CrimsonLock
                                            isSelected -> SovereignEmerald
                                            else -> ElectricCyan
                                        }
                                    )
                                }
                                Text(
                                    model.validationMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (model.isValid) MaterialTheme.colorScheme.onSurfaceVariant else CrimsonLock
                                )
                                Text(
                                    "${model.sourceKind.label} · ${LocalRuntimeAssetManager.formatBytes(model.sizeBytes)} · " +
                                        "slug: ${model.modelSlug}" +
                                        if (model.sha256Fingerprint.isNotBlank()) " · SHA ${model.sha256Fingerprint.take(10)}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                                    ) {
                                        model.recommendedRoles.forEach { role ->
                                            StatusBeaconPill(role, AmberSignal)
                                        }
                                    }
                                    if (model.isValid) {
                                        Spacer(Modifier.size(8.dp))
                                        OutlinedButton(
                                            onClick = { onSelectGgufModel(model) },
                                            enabled = !isSelected,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("switch_gguf_model_${model.id}")
                                        ) {
                                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text(
                                                if (isSelected) "Selected" else "Switch Active",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (modelSwitchHistory.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("Recent Model-Switching Bridge Events", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    modelSwitchHistory.take(4).forEach { ev ->
                        Text(
                            "${switchTimeFmt.format(Date(ev.timestampMs))} · ${ev.fromModel} -> ${ev.toModel} (${ev.reason})",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 1. Direct .gguf / Python / Runtime Files Upload & Full Auto-Setup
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
                    Icon(Icons.Default.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Local .gguf, Python & Runtime Auto-Setup", style = MaterialTheme.typography.titleMedium)
                }
                if (settings.activeGgufModelName.isNotBlank()) {
                    StatusBeaconPill(settings.activeGgufModelName.take(16), SovereignEmerald)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Upload local .gguf weights, .py agent tools, or runtime scripts directly from your Samsung phone. " +
                    "Aegis verifies headers, extracts Python symbols, writes Ollama Modelfile + llama-server launch scripts to your workspace, and activates them automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onUploadLocalRuntimeFiles,
                enabled = !isRuntimeBusy,
                modifier = Modifier.fillMaxWidth().testTag("upload_runtime_files_button")
            ) {
                if (isRuntimeBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.size(8.dp))
                Text(if (isRuntimeBusy) "Auto-Configuring & Integrating..." else "Direct Upload .gguf / .py / Runtime Files")
            }

            if (runtimeAssets.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "No local .gguf models or .py plugins uploaded yet. Tap above to select one or multiple files for instant auto-setup.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    runtimeAssets.forEach { asset ->
                        val isGguf = asset.assetType == "GGUF_MODEL"
                        val isExpanded = expandedScriptId == asset.id
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(
                                if (asset.isActive) 1.5.dp else 1.dp,
                                if (asset.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                if (isGguf) Icons.Default.Memory else Icons.Default.Terminal,
                                                contentDescription = null,
                                                tint = if (asset.isActive) SovereignEmerald else ElectricCyan,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(asset.fileName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        }
                                        Text(
                                            "${asset.metadataSummary} · SHA ${asset.sha256.take(12)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (asset.detectedSymbols.isNotBlank()) {
                                            Text(
                                                "Auto-detected: ${asset.detectedSymbols}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ElectricCyan,
                                                fontFamily = JetBrainsMonoFontFamily
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (asset.isActive) {
                                            StatusBeaconPill("ACTIVE", SovereignEmerald)
                                        }
                                        IconButton(onClick = { expandedScriptId = if (isExpanded) null else asset.id }) {
                                            Icon(
                                                if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = "Toggle auto-setup script"
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onActivateRuntimeAsset(asset) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("activate_asset_${asset.id}")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text(
                                            when {
                                                isGguf && asset.isActive -> "Active Model"
                                                isGguf -> "Activate Model"
                                                asset.isActive -> "Pause Tool"
                                                else -> "Activate Tool"
                                            },
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    Text(
                                        LocalRuntimeAssetManager.formatBytes(asset.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    Spacer(Modifier.weight(1f))
                                    IconButton(onClick = { onDeleteRuntimeAsset(asset.id) }) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Delete runtime asset",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (isExpanded && asset.generatedSetupScript.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        asset.generatedSetupScript,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.small)
                                            .background(MaterialTheme.colorScheme.surface)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                                            .padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Heavy AI Controls, Master System Prompt & Deep Thinking Tuning
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text("Heavy AI Engine Controls & Master System Prompt", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Applies globally across the Primary Operator, local Ollama/llama.cpp models, workforce agents, and autonomous DevOps pipelines.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            // Full Thinking Mode Master Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Full Behind-the-Scenes Thinking & Tracing", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Forces deep reasoning traces (<think>), prompt logs & execution transcripts across ALL models & agents.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = fullThinking,
                    onCheckedChange = { fullThinking = it },
                    modifier = Modifier.testTag("full_thinking_master_switch")
                )
            }

            Spacer(Modifier.height(10.dp))
            Text("Reasoning Depth & Trace Granularity", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReasoningEffortLevel.entries.forEach { level ->
                    FilterChip(
                        selected = reasoningEffort == level,
                        onClick = { reasoningEffort = level },
                        label = { Text(level.label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("reasoning_effort_${level.name}")
                    )
                }
            }
            Text(
                reasoningEffort.description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = masterPrompt,
                onValueChange = { masterPrompt = it },
                label = { Text("Master System Prompt (Injected into ALL AI & Agents)") },
                minLines = 3,
                maxLines = 7,
                modifier = Modifier.fillMaxWidth().testTag("master_system_prompt_input")
            )

            Spacer(Modifier.height(12.dp))
            Text("Temperature: ${"%.2f".format(Locale.US, temperature)}", style = MaterialTheme.typography.labelSmall)
            Slider(value = temperature, onValueChange = { temperature = it }, valueRange = 0f..1.5f)

            Text("Top-P (Nucleus Sampling): ${"%.2f".format(Locale.US, topP)}", style = MaterialTheme.typography.labelSmall)
            Slider(value = topP, onValueChange = { topP = it }, valueRange = 0.1f..1.0f)

            Text("Top-K: ${topK.toInt()}  ·  Repeat Penalty: ${"%.2f".format(Locale.US, repeatPenalty)}", style = MaterialTheme.typography.labelSmall)
            Slider(value = topK, onValueChange = { topK = it }, valueRange = 1f..100f)
            Slider(value = repeatPenalty, onValueChange = { repeatPenalty = it }, valueRange = 1.0f..1.4f)

            Spacer(Modifier.height(6.dp))
            Text("Context Window (num_ctx): $contextWindow tokens", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(4096, 8192, 16384, 32768, 65536, 131072).forEach { ctx ->
                    FilterChip(
                        selected = contextWindow == ctx,
                        onClick = { contextWindow = ctx },
                        label = { Text("${ctx / 1024}K", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Max Output Tokens: ${maxOutTokens.toInt()}", style = MaterialTheme.typography.labelSmall)
            Slider(value = maxOutTokens, onValueChange = { maxOutTokens = it }, valueRange = 512f..16384f)

            Text(
                "Hardware Tuning — GPU Offload Layers: ${gpuLayers.toInt()}  ·  CPU Threads: ${cpuThreads.toInt()}",
                style = MaterialTheme.typography.labelSmall
            )
            Slider(value = gpuLayers, onValueChange = { gpuLayers = it }, valueRange = 0f..99f)
            Slider(value = cpuThreads, onValueChange = { cpuThreads = it }, valueRange = 1f..16f)

            OutlinedTextField(
                value = seedText,
                onValueChange = { seedText = it.filter { ch -> ch.isDigit() || ch == '-' }.take(10) },
                label = { Text("Deterministic Seed (-1 = random)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onSaveHeavyAiControls(
                            masterPrompt,
                            temperature,
                            topP,
                            topK.toInt(),
                            repeatPenalty,
                            contextWindow,
                            maxOutTokens.toInt(),
                            gpuLayers.toInt(),
                            cpuThreads.toInt(),
                            seedText.toIntOrNull() ?: -1,
                            fullThinking,
                            reasoningEffort
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("save_heavy_ai_controls_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Save Heavy AI Settings")
                }
                OutlinedButton(
                    onClick = {
                        masterPrompt = SovereignSettings.DEFAULT_MASTER_SYSTEM_PROMPT
                        temperature = 0.25f
                        topP = 0.90f
                        topK = 40f
                        repeatPenalty = 1.10f
                        contextWindow = 16384
                        maxOutTokens = 4096f
                        gpuLayers = 32f
                        cpuThreads = 6f
                        seedText = "-1"
                        fullThinking = true
                        reasoningEffort = ReasoningEffortLevel.MAX_DEEP_TRACE
                    }
                ) {
                    Text("Reset")
                }
            }
        }
    }
}

@Composable
fun AiTracingAndBackupsPanel(
    settings: SovereignSettings,
    traces: List<AiTraceEventEntity>,
    backupExports: List<BackupExportRecordEntity>,
    isBackupBusy: Boolean,
    hasShareableArchive: Boolean,
    onSaveBackupSchedule: (
        autoBackupEnabled: Boolean,
        intervalHours: Int,
        emailRecipient: String,
        emailRelayUrl: String,
        emailRelayToken: String,
        allowEmailRelayEgress: Boolean
    ) -> Unit,
    onPickSamsungBackupFolder: () -> Unit,
    onExportTracesNow: () -> Unit,
    onTriggerWorkManagerNow: () -> Unit,
    onShareLatestToProtonMail: () -> Unit,
    onClearAiTraces: () -> Unit,
    modifier: Modifier = Modifier
) {
    var autoEnabled by remember(settings.autoBackupEnabled) { mutableStateOf(settings.autoBackupEnabled) }
    var intervalHours by remember(settings.backupIntervalHours) { mutableIntStateOf(settings.backupIntervalHours) }
    var emailRecipient by remember(settings.backupEmailRecipient) { mutableStateOf(settings.backupEmailRecipient) }
    var relayUrl by remember(settings.backupEmailRelayUrl) { mutableStateOf(settings.backupEmailRelayUrl) }
    var relayToken by remember(settings.backupEmailRelayToken) { mutableStateOf(settings.backupEmailRelayToken) }
    var allowRelayEgress by remember(settings.allowEmailRelayEgress) { mutableStateOf(settings.allowEmailRelayEgress) }

    var activeFilter by remember { mutableStateOf("ALL") }
    var expandedTraceId by remember { mutableStateOf<Long?>(null) }
    val dtFormat = remember { SimpleDateFormat("MM/dd HH:mm:ss", Locale.US) }

    val filteredTraces = remember(traces, activeFilter) {
        when (activeFilter) {
            "ALL" -> traces
            else -> traces.filter { it.sourceComponent == activeFilter }
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. 6-Hour Auto-Export Scheduler + Samsung Local Folder + Proton Mail Delivery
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
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("6-Hour Auto Backup & Transcript Export", style = MaterialTheme.typography.titleMedium)
                }
                StatusBeaconPill(
                    label = if (autoEnabled) "EVERY ${intervalHours}H" else "PAUSED",
                    accentColor = if (autoEnabled) SovereignEmerald else AmberSignal
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Android WorkManager automatically compresses your SHA-256 audit ledger, full AI thinking traces, and recent workspace file changes into a .zip archive every ${intervalHours} hours — saving to your dedicated Samsung phone folder and triggering secure HTTPS external transmission to ${emailRecipient.ifBlank { "iconickass@proton.me" }}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Enable Persistent Auto-Export Schedule", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = autoEnabled,
                    onCheckedChange = { autoEnabled = it },
                    modifier = Modifier.testTag("auto_backup_switch")
                )
            }

            Spacer(Modifier.height(6.dp))
            Text("Schedule Cadence", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(1, 3, 6, 12, 24).forEach { hrs ->
                    FilterChip(
                        selected = intervalHours == hrs,
                        onClick = { intervalHours = hrs },
                        label = { Text(if (hrs == 6) "6 Hours (Default)" else "${hrs}h", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            // Dedicated Samsung Folder Binder
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dedicated Samsung Phone Backup Folder", style = MaterialTheme.typography.labelMedium)
                        Text(
                            settings.samsungBackupFolderLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = ElectricCyan,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                    OutlinedButton(
                        onClick = onPickSamsungBackupFolder,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("pick_samsung_folder_button")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Choose Folder", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = emailRecipient,
                onValueChange = { emailRecipient = it },
                label = { Text("Backup Email Recipient") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("backup_email_recipient_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = relayUrl,
                onValueChange = { relayUrl = it },
                label = { Text("Optional Silent 6h HTTPS Email Relay URL (e.g. self-hosted webhook)") },
                placeholder = { Text("https://relay.yourdomain.com/send") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = relayToken,
                onValueChange = { relayToken = it },
                label = { Text("Optional Relay Bearer Token (kept locally, never exported)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Authorize HTTPS Email Relay Egress", style = MaterialTheme.typography.bodySmall)
                Switch(checked = allowRelayEgress, onCheckedChange = { allowRelayEgress = it })
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    onSaveBackupSchedule(autoEnabled, intervalHours, emailRecipient, relayUrl, relayToken, allowRelayEgress)
                },
                modifier = Modifier.fillMaxWidth().testTag("save_backup_schedule_button")
            ) {
                Text("Save 6-Hour Auto-Export Schedule")
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onExportTracesNow,
                    enabled = !isBackupBusy,
                    modifier = Modifier.weight(1f).testTag("export_traces_now_button")
                ) {
                    if (isBackupBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.size(6.dp))
                    Text("Export ZIP Now", style = MaterialTheme.typography.labelMedium)
                }
                Button(
                    onClick = onShareLatestToProtonMail,
                    enabled = !isBackupBusy,
                    modifier = Modifier.weight(1f).testTag("share_proton_mail_button")
                ) {
                    Icon(Icons.Default.Mail, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(if (hasShareableArchive) "Email ZIP" else "Export & Email", style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onTriggerWorkManagerNow,
                enabled = !isBackupBusy,
                modifier = Modifier.fillMaxWidth().testTag("trigger_workmanager_backup_button")
            ) {
                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Run WorkManager Background ZIP Task Now", style = MaterialTheme.typography.labelMedium)
            }

            if (backupExports.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Recent Scheduled & Manual Backups (${backupExports.size})", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    backupExports.take(6).forEach { rec ->
                        val statusColor = when (rec.emailDeliveryStatus) {
                            "RELAY_SENT" -> SovereignEmerald
                            "FAILED", "BLOCKED_AIR_GAP" -> AmberSignal
                            else -> ElectricCyan
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                                .padding(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${dtFormat.format(Date(rec.createdAt))} · ${rec.triggerType} (${rec.traceCount} traces)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    rec.emailDeliveryStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                            Text(
                                "Folder: ${rec.localFolderStatus} (${rec.samsungFolderLabel}) -> ${rec.emailRecipient}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. Live Behind-the-Scenes AI Thinking, Monitoring & Transcript Feed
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
                    Icon(Icons.Default.Psychology, contentDescription = null, tint = AmberSignal)
                    Text("Live AI Thinking & Transcripts (${filteredTraces.size})", style = MaterialTheme.typography.titleMedium)
                }
                IconButton(onClick = onClearAiTraces) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear AI traces")
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "ALL" to "All AI",
                    "PRIMARY_OPERATOR" to "Operator",
                    "LOCAL_LLM" to "Local LLM",
                    "MODEL_BRIDGE" to "Model Bridge",
                    "AUTONOMOUS_DEVOPS" to "DevOps",
                    "RUNTIME_AUTO_SETUP" to "Runtime"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = activeFilter == key,
                        onClick = { activeFilter = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            if (filteredTraces.isEmpty()) {
                Text(
                    "No thinking traces captured for this filter yet. Every Primary Operator command, Local LLM call, Runtime Upload, and DevOps pipeline automatically records full thinking traces here and on the Web App.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredTraces.take(40).forEach { trace ->
                        val isExpanded = expandedTraceId == trace.id
                        val badgeTint = when (trace.status) {
                            "ERROR", "BLOCKED" -> CrimsonLock
                            "COMPLETED" -> SovereignEmerald
                            else -> AmberSignal
                        }
                        Surface(
                            onClick = { expandedTraceId = if (isExpanded) null else trace.id },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "[${trace.sourceComponent}] ${trace.agentName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            "${dtFormat.format(Date(trace.createdAt))} · ${trace.modelName} · ${trace.durationMs}ms · ~${trace.estimatedTokens} tok",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    }
                                    StatusBeaconPill(trace.status, badgeTint)
                                }

                                if (trace.inputPrompt.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Prompt: ${trace.inputPrompt.take(if (isExpanded) 1200 else 140)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                if (trace.thinkingTrace.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("BEHIND-THE-SCENES THINKING TRACE", style = MaterialTheme.typography.labelSmall, color = AmberSignal, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        if (isExpanded) trace.thinkingTrace else trace.thinkingTrace.take(260) + if (trace.thinkingTrace.length > 260) "..." else "",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.small)
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(8.dp)
                                    )
                                }

                                if (isExpanded && trace.outputTranscript.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("OUTPUT TRANSCRIPT", style = MaterialTheme.typography.labelSmall, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        trace.outputTranscript.take(2000),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.small)
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(8.dp)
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
