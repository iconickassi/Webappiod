package com.example.engine.ai

import com.example.data.local.LocalRuntimeAssetEntity
import com.example.data.preferences.SovereignPreferencesRepository
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class ModelSwitchEvent(
    val timestampMs: Long = System.currentTimeMillis(),
    val fromModel: String,
    val toModel: String,
    val reason: String,
    val actor: String
)

data class ResolvedExecutionModel(
    val modelSlug: String,
    val displayLabel: String,
    val ggufModel: DetectedGgufModel?,
    val switchedFromSlug: String?,
    val switchReason: String?,
    val effectiveSettings: SovereignSettings
)

/**
 * Runtime bridge connecting the validated local .gguf file system catalog to the local LLM engine
 * and AutonomousAgentEngine. Enables safe manual switching, inline agent-execution model switching
 * (via natural-language commands or @model:<slug>), and role-aware automatic model routing.
 */
class LocalLlmModelBridge(
    private val scanner: GgufFileSystemInterface,
    private val repository: SovereignIdeRepository,
    private val prefsRepo: SovereignPreferencesRepository
) {
    private val _scanResult = MutableStateFlow<GgufScanResult?>(null)
    val scanResult: StateFlow<GgufScanResult?> = _scanResult.asStateFlow()

    private val _detectedModels = MutableStateFlow<List<DetectedGgufModel>>(emptyList())
    val detectedModels: StateFlow<List<DetectedGgufModel>> = _detectedModels.asStateFlow()

    private val _activeModel = MutableStateFlow<DetectedGgufModel?>(null)
    val activeModel: StateFlow<DetectedGgufModel?> = _activeModel.asStateFlow()

    private val _switchHistory = MutableStateFlow<List<ModelSwitchEvent>>(emptyList())
    val switchHistory: StateFlow<List<ModelSwitchEvent>> = _switchHistory.asStateFlow()

    suspend fun scanAndSyncFolder(
        accountId: Long,
        treeUriString: String,
        folderLabel: String,
        currentSettings: SovereignSettings
    ): GgufScanResult {
        val result = scanner.scanFolder(treeUriString, folderLabel, includeAppVaultModels = true)
        _scanResult.value = result
        _detectedModels.value = result.models

        val validModels = result.models.filter { it.isValid }
        // Reconcile currently active model with newly scanned catalog
        val matchedActive = validModels.firstOrNull {
            it.locationRef == currentSettings.activeGgufLocalPath ||
                it.modelSlug.equals(currentSettings.activeGgufModelName, ignoreCase = true)
        } ?: validModels.firstOrNull()

        if (matchedActive != null) {
            _activeModel.value = matchedActive
            if (currentSettings.activeGgufModelName.isBlank()) {
                prefsRepo.updateActiveGgufModel(matchedActive.modelSlug, matchedActive.locationRef)
            }
        } else if (validModels.isEmpty()) {
            _activeModel.value = null
        }

        repository.appendCryptoAudit(
            eventType = "MODEL_INTERACTION",
            actor = "GGUF_FS_BRIDGE",
            target = result.folderLabel,
            verdict = if (result.error == null) "ALLOW" else "ERROR",
            payloadSummary = "Scanned GGUF folder: ${result.validCount} verified, ${result.invalidCount} invalid",
            accountId = accountId
        )
        return result
    }

    suspend fun selectModel(
        accountId: Long,
        model: DetectedGgufModel,
        reason: String,
        actor: String = "IDE_USER"
    ): Result<DetectedGgufModel> {
        if (!model.isValid) {
            return Result.failure(
                IllegalArgumentException("Refused to load invalid .gguf '${model.fileName}': ${model.validationMessage}")
            )
        }
        val previous = _activeModel.value?.modelSlug ?: "default"
        _activeModel.value = model
        prefsRepo.updateActiveGgufModel(model.modelSlug, model.locationRef)

        // Ensure a corresponding runtime asset record exists and is active in Room
        val existingAssets = repository.getRuntimeAssetsOnce(accountId)
        val existing = existingAssets.firstOrNull {
            it.assetType == "GGUF_MODEL" &&
                (it.localPath == model.locationRef || it.sourceUri == model.locationRef || it.fileName == model.fileName)
        }
        val assetId = if (existing != null) {
            existing.id
        } else {
            repository.upsertRuntimeAsset(
                LocalRuntimeAssetEntity(
                    accountId = accountId,
                    fileName = model.fileName,
                    assetType = "GGUF_MODEL",
                    localPath = model.locationRef,
                    sourceUri = model.locationRef,
                    sizeBytes = model.sizeBytes,
                    sha256 = model.sha256Fingerprint,
                    metadataSummary = model.validationMessage,
                    detectedSymbols = "model=${model.modelSlug}, arch=${model.architecture}, quant=${model.quantizationTag}, tensors=${model.tensorCount}",
                    generatedSetupScript = "llama-server --model \"${model.locationRef}\" --host 127.0.0.1 --port 8080",
                    isActive = true,
                    autoConfigured = true
                )
            )
        }
        repository.activateGgufModel(accountId, assetId)

        recordSwitchEvent(
            accountId = accountId,
            fromModel = previous,
            toModel = model.modelSlug,
            reason = reason,
            actor = actor
        )
        return Result.success(model)
    }

    /**
     * Resolves which validated .gguf model should handle the current agent execution step.
     * Priority:
     * 1) Explicit inline model switch directive in user prompt (e.g. "@model:qwen", "use model deepseek", "switch model to llama")
     * 2) Role/Vibe-aware automatic switching across validated folder .gguf models when ggufAutoSwitchDuringAgent is ON
     * 3) Currently selected active GGUF model in the bridge (or settings.llmModelName fallback)
     */
    suspend fun resolveModelForAgentStep(
        accountId: Long,
        prompt: String,
        vibeMode: String,
        settings: SovereignSettings
    ): ResolvedExecutionModel {
        val validModels = _detectedModels.value.filter { it.isValid }
        val currentActive = _activeModel.value
            ?: validModels.firstOrNull { it.modelSlug.equals(settings.activeGgufModelName, ignoreCase = true) }

        // 1. Check for explicit inline model switch command during agent execution
        val explicitMatch = matchExplicitModelDirective(prompt, validModels)
        if (explicitMatch != null) {
            val prevSlug = currentActive?.modelSlug ?: settings.activeGgufModelName.ifBlank { settings.llmModelName }
            val switched = !explicitMatch.modelSlug.equals(prevSlug, ignoreCase = true)
            if (switched) {
                selectModel(
                    accountId = accountId,
                    model = explicitMatch,
                    reason = "Inline agent command model switch",
                    actor = "PRIMARY_OPERATOR"
                )
            }
            return buildResolved(
                selected = explicitMatch,
                switchedFrom = if (switched) prevSlug else null,
                switchReason = if (switched) "Explicit agent command requested '${explicitMatch.modelSlug}'" else null,
                baseSettings = settings
            )
        }

        // 2. Auto-switch across validated folder models based on prompt intent & Vibe Mode when enabled
        if (settings.ggufAutoSwitchDuringAgent && validModels.size > 1) {
            val best = chooseBestModelForTask(prompt, vibeMode, validModels)
            if (best != null) {
                val prevSlug = currentActive?.modelSlug ?: settings.activeGgufModelName.ifBlank { settings.llmModelName }
                val switched = !best.modelSlug.equals(prevSlug, ignoreCase = true)
                if (switched) {
                    _activeModel.value = best
                    recordSwitchEvent(
                        accountId = accountId,
                        fromModel = prevSlug,
                        toModel = best.modelSlug,
                        reason = "Auto-routed for $vibeMode task",
                        actor = "MODEL_BRIDGE_ROUTER"
                    )
                }
                return buildResolved(
                    selected = best,
                    switchedFrom = if (switched) prevSlug else null,
                    switchReason = if (switched) "Auto-switched to ${best.modelSlug} (${best.recommendedRoles.joinToString()}) for $vibeMode" else null,
                    baseSettings = settings
                )
            }
        }

        // 3. Default to active bridge model or configured settings model
        if (currentActive != null) {
            return buildResolved(
                selected = currentActive,
                switchedFrom = null,
                switchReason = null,
                baseSettings = settings
            )
        }

        val fallbackSlug = settings.activeGgufModelName.ifBlank { settings.llmModelName.ifBlank { "qwen2.5-coder:7b" } }
        return ResolvedExecutionModel(
            modelSlug = fallbackSlug,
            displayLabel = fallbackSlug,
            ggufModel = null,
            switchedFromSlug = null,
            switchReason = null,
            effectiveSettings = settings
        )
    }

    private fun buildResolved(
        selected: DetectedGgufModel,
        switchedFrom: String?,
        switchReason: String?,
        baseSettings: SovereignSettings
    ): ResolvedExecutionModel {
        val boundedCtx = selected.contextLengthHint?.let { hint ->
            baseSettings.contextWindowTokens.coerceAtMost(hint).coerceAtLeast(2048)
        } ?: baseSettings.contextWindowTokens
        val effective = baseSettings.copy(
            activeGgufModelName = selected.modelSlug,
            activeGgufLocalPath = selected.locationRef,
            llmModelName = selected.modelSlug,
            contextWindowTokens = boundedCtx
        )
        return ResolvedExecutionModel(
            modelSlug = selected.modelSlug,
            displayLabel = "${selected.modelSlug} (${selected.quantizationTag})",
            ggufModel = selected,
            switchedFromSlug = switchedFrom,
            switchReason = switchReason,
            effectiveSettings = effective
        )
    }

    private fun matchExplicitModelDirective(prompt: String, validModels: List<DetectedGgufModel>): DetectedGgufModel? {
        if (validModels.isEmpty()) return null
        val lower = prompt.lowercase(Locale.US)

        // Check @model:<name> syntax first
        val atMatch = Regex("""@model:([a-z0-9._-]+)""").find(lower)?.groupValues?.get(1)
        if (!atMatch.isNullOrBlank()) {
            val found = validModels.firstOrNull {
                it.modelSlug.lowercase(Locale.US).contains(atMatch) ||
                    it.fileName.lowercase(Locale.US).contains(atMatch)
            }
            if (found != null) return found
        }

        // Check natural language "switch model to X" / "use model X" / "run with X.gguf"
        val wantsSwitch = lower.contains("switch model") ||
            lower.contains("use model") ||
            lower.contains("change model") ||
            lower.contains("load model") ||
            lower.contains(".gguf")
        if (!wantsSwitch) return null

        return validModels.maxByOrNull { model ->
            var score = 0
            val slug = model.modelSlug.lowercase(Locale.US)
            val fname = model.fileName.lowercase(Locale.US)
            if (lower.contains(fname)) score += 100
            if (lower.contains(slug)) score += 80
            slug.split('-', '_', '.').filter { it.length >= 3 }.forEach { token ->
                if (lower.contains(token)) score += 15
            }
            if (model.architecture.isNotBlank() && lower.contains(model.architecture.lowercase(Locale.US))) {
                score += 10
            }
            score
        }?.takeIf { candidate ->
            val slug = candidate.modelSlug.lowercase(Locale.US)
            lower.contains(candidate.fileName.lowercase(Locale.US)) ||
                lower.contains(slug) ||
                slug.split('-', '_', '.').any { it.length >= 4 && lower.contains(it) }
        }
    }

    private fun chooseBestModelForTask(
        prompt: String,
        vibeMode: String,
        validModels: List<DetectedGgufModel>
    ): DetectedGgufModel? {
        val lower = prompt.lowercase(Locale.US)
        val wantsReasoning = vibeMode == "ARCHITECT_DEEP" || vibeMode == "SECURITY_HARDEN" ||
            lower.contains("architect") || lower.contains("audit") || lower.contains("security") || lower.contains("plan")
        val wantsFast = vibeMode == "RAPID_PROTOTYPE" || lower.contains("quick") || lower.contains("prototype")
        val wantsCode = lower.contains("code") || lower.contains("build") || lower.contains("kotlin") ||
            lower.contains("python") || lower.contains("refactor") || lower.contains("fix") || lower.contains("html")

        return validModels.maxByOrNull { model ->
            var score = 0
            if (wantsReasoning && "REASONING" in model.recommendedRoles) score += 50
            if (wantsCode && "CODE" in model.recommendedRoles) score += 45
            if (wantsFast && "FAST" in model.recommendedRoles) score += 40
            if (wantsReasoning) {
                // Prefer larger models for deep architecture/security
                score += (model.sizeBytes / (512L * 1024L * 1024L)).toInt().coerceAtMost(20)
            } else if (wantsFast) {
                // Prefer lighter models for rapid iteration
                score += (20 - (model.sizeBytes / (512L * 1024L * 1024L)).toInt()).coerceAtLeast(0)
            }
            score
        }
    }

    private suspend fun recordSwitchEvent(
        accountId: Long,
        fromModel: String,
        toModel: String,
        reason: String,
        actor: String
    ) {
        val event = ModelSwitchEvent(
            fromModel = fromModel,
            toModel = toModel,
            reason = reason,
            actor = actor
        )
        _switchHistory.update { (listOf(event) + it).take(20) }
        repository.appendCryptoAudit(
            eventType = "MODEL_INTERACTION",
            actor = actor,
            target = "gguf_switch:$toModel",
            verdict = "ALLOW",
            payloadSummary = "Switched active GGUF model: $fromModel -> $toModel ($reason)",
            accountId = accountId
        )
    }
}
