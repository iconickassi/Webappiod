package com.example.engine.ai

import com.example.data.preferences.LlmProviderType
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.security.ZeroTrustGuard
import com.example.engine.telemetry.AgentNetworkEgressMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class LlmCallResult {
    data class Success(
        val text: String,
        val model: String,
        val thinkingTrace: String = "",
        val durationMs: Long = 0L
    ) : LlmCallResult()
    data class BlockedByZeroTrust(val reason: String) : LlmCallResult()
    data class Error(val message: String) : LlmCallResult()
}

sealed class ModelDiscoveryResult {
    data class Success(val models: List<String>) : ModelDiscoveryResult()
    data class BlockedByZeroTrust(val reason: String) : ModelDiscoveryResult()
    data class Error(val message: String) : ModelDiscoveryResult()
}

data class RuntimeBridgeSyncResult(
    val ok: Boolean,
    val message: String
)

/**
 * Sovereign HTTP client for local self-hosted LLM runtimes (Ollama, llama.cpp, LM Studio, LocalAI).
 * Propagates all heavy AI inference parameters, extracts <think> / reasoning_content traces,
 * verifies every outbound request via ZeroTrustGuard, and records every call in the AI Trace Ledger.
 */
class LocalLlmClient(
    private val repository: SovereignIdeRepository
) {
    private val client = OkHttpClient.Builder()
        .addInterceptor(AgentNetworkEgressMonitor.createOkHttpInterceptor("Primary Operator"))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun discoverModels(settings: SovereignSettings): ModelDiscoveryResult =
        withContext(Dispatchers.IO) {
            val baseUrl = settings.llmEndpointUrl.trimEnd('/')
            val endpoint = when (settings.llmProvider) {
                LlmProviderType.OLLAMA_LOCAL -> "$baseUrl/api/tags"
                LlmProviderType.OPENAI_COMPATIBLE_LOCAL -> "$baseUrl/v1/models"
                LlmProviderType.ON_DEVICE_AUTONOMOUS -> {
                    val active = settings.activeGgufModelName.ifBlank { "aegis-on-device-ast-v1" }
                    return@withContext ModelDiscoveryResult.Success(listOf(active))
                }
            }

            val validation = ZeroTrustGuard.validateEgressUrl(
                rawUrl = endpoint,
                airGapEnforced = settings.airGapEnforced,
                allowLanLlm = settings.allowLanLlm,
                hostAllowlistCsv = settings.hostAllowlist
            )
            if (!validation.allowed) {
                repository.logAudit("EGRESS_BLOCK", "LLM_CLIENT", endpoint, "DENY", validation.reason)
                AgentNetworkEgressMonitor.recordBlockedAttempt("Primary Operator", endpoint, validation.reason, method = "GET")
                return@withContext ModelDiscoveryResult.BlockedByZeroTrust(validation.reason)
            }

            repository.logAudit("EGRESS_ALLOW", "LLM_CLIENT", endpoint, "ALLOW", validation.reason)

            try {
                val reqBuilder = Request.Builder().url(endpoint).get()
                if (settings.llmBearerToken.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer ${settings.llmBearerToken}")
                }
                client.newCall(reqBuilder.build()).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext ModelDiscoveryResult.Error(
                            "Local runtime returned HTTP ${response.code}: ${body.take(180)}"
                        )
                    }
                    val root = JSONObject(body)
                    val names = mutableListOf<String>()
                    when (settings.llmProvider) {
                        LlmProviderType.OLLAMA_LOCAL -> {
                            val arr = root.optJSONArray("models") ?: JSONArray()
                            for (i in 0 until arr.length()) {
                                val name = arr.optJSONObject(i)?.optString("name").orEmpty()
                                if (name.isNotBlank()) names.add(name)
                            }
                        }
                        LlmProviderType.OPENAI_COMPATIBLE_LOCAL -> {
                            val arr = root.optJSONArray("data") ?: JSONArray()
                            for (i in 0 until arr.length()) {
                                val id = arr.optJSONObject(i)?.optString("id").orEmpty()
                                if (id.isNotBlank()) names.add(id)
                            }
                        }
                        LlmProviderType.ON_DEVICE_AUTONOMOUS -> Unit
                    }
                    ModelDiscoveryResult.Success(names)
                }
            } catch (e: Exception) {
                ModelDiscoveryResult.Error(
                    "Unable to reach local LLM server at $baseUrl (${e.message ?: "connection refused"}). " +
                        "Start Ollama / llama.cpp locally or switch to On-Device Sovereign Engine."
                )
            }
        }

    suspend fun chatCompletion(
        settings: SovereignSettings,
        systemPrompt: String,
        userPrompt: String,
        modelOverride: String? = null,
        ggufLocationRef: String? = null,
        agentName: String = "Primary Operator"
    ): LlmCallResult = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val baseUrl = settings.llmEndpointUrl.trimEnd('/')
        val endpoint = when (settings.llmProvider) {
            LlmProviderType.OLLAMA_LOCAL -> "$baseUrl/api/chat"
            LlmProviderType.OPENAI_COMPATIBLE_LOCAL -> "$baseUrl/v1/chat/completions"
            LlmProviderType.ON_DEVICE_AUTONOMOUS -> {
                return@withContext LlmCallResult.Error("On-device engine does not use HTTP.")
            }
        }

        val validation = ZeroTrustGuard.validateEgressUrl(
            rawUrl = endpoint,
            airGapEnforced = settings.airGapEnforced,
            allowLanLlm = settings.allowLanLlm,
            hostAllowlistCsv = settings.hostAllowlist
        )
        if (!validation.allowed) {
            repository.logAudit("EGRESS_BLOCK", "AGENT_LLM", endpoint, "DENY", validation.reason)
            AgentNetworkEgressMonitor.recordBlockedAttempt(agentName, endpoint, validation.reason, method = "POST")
            return@withContext LlmCallResult.BlockedByZeroTrust(validation.reason)
        }

        val effectiveModel = modelOverride?.takeIf { it.isNotBlank() }
            ?: settings.activeGgufModelName.ifBlank { settings.llmModelName.ifBlank { "qwen2.5-coder:7b" } }
        repository.logAudit("EGRESS_ALLOW", "AGENT_LLM", endpoint, "ALLOW", "Model: $effectiveModel")

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            put(JSONObject().put("role", "user").put("content", userPrompt))
        }

        val payload = JSONObject().apply {
            put("model", effectiveModel)
            put("messages", messages)
            put("stream", false)
            if (settings.llmProvider == LlmProviderType.OLLAMA_LOCAL) {
                put(
                    "options",
                    JSONObject().apply {
                        put("temperature", settings.temperature.toDouble())
                        put("top_p", settings.topP.toDouble())
                        put("top_k", settings.topK)
                        put("repeat_penalty", settings.repeatPenalty.toDouble())
                        put("num_ctx", settings.contextWindowTokens)
                        put("num_predict", settings.maxOutputTokens)
                        put("num_gpu", settings.gpuOffloadLayers)
                        put("num_thread", settings.cpuThreads)
                        if (settings.deterministicSeed >= 0) put("seed", settings.deterministicSeed)
                    }
                )
            } else if (settings.llmProvider == LlmProviderType.OPENAI_COMPATIBLE_LOCAL) {
                put("temperature", settings.temperature.toDouble())
                put("top_p", settings.topP.toDouble())
                put("max_tokens", settings.maxOutputTokens)
                if (settings.deterministicSeed >= 0) put("seed", settings.deterministicSeed)
            }
        }

        try {
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .header(AgentNetworkEgressMonitor.INTERNAL_AGENT_HEADER, agentName)
                .post(payload.toString().toRequestBody(jsonMediaType))
            if (settings.llmBearerToken.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${settings.llmBearerToken}")
            }
            if (!ggufLocationRef.isNullOrBlank()) {
                reqBuilder.addHeader("X-Aegis-GGUF-Model", effectiveModel)
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val elapsed = System.currentTimeMillis() - startedAt
                if (!response.isSuccessful) {
                    return@withContext LlmCallResult.Error(
                        "Local LLM HTTP ${response.code}: ${rawBody.take(240)}"
                    )
                }
                val root = JSONObject(rawBody)
                var rawContent = ""
                var explicitReasoning = ""
                when (settings.llmProvider) {
                    LlmProviderType.OLLAMA_LOCAL -> {
                        val msgObj = root.optJSONObject("message")
                        rawContent = msgObj?.optString("content").orEmpty()
                        explicitReasoning = msgObj?.optString("thinking").orEmpty()
                    }
                    LlmProviderType.OPENAI_COMPATIBLE_LOCAL -> {
                        val msgObj = root.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                        rawContent = msgObj?.optString("content").orEmpty()
                        explicitReasoning = msgObj?.optString("reasoning_content").orEmpty()
                    }
                    LlmProviderType.ON_DEVICE_AUTONOMOUS -> Unit
                }

                // Extract <think>...</think> blocks if present
                val thinkRegex = Regex("<think>([\\s\\S]*?)</think>", RegexOption.IGNORE_CASE)
                val inlineThoughts = thinkRegex.findAll(rawContent).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
                val combinedThinking = listOf(explicitReasoning.trim(), inlineThoughts).filter { it.isNotEmpty() }.joinToString("\n\n")
                val cleanedContent = rawContent.replace(thinkRegex, "").trim()

                if (cleanedContent.isBlank() && combinedThinking.isBlank()) {
                    LlmCallResult.Error("Local LLM returned an empty completion payload.")
                } else {
                    LlmCallResult.Success(
                        text = cleanedContent.ifBlank { rawContent },
                        model = effectiveModel,
                        thinkingTrace = combinedThinking,
                        durationMs = elapsed
                    )
                }
            }
        } catch (e: Exception) {
            LlmCallResult.Error(
                "Local LLM server unreachable at $endpoint (${e.message ?: "connection failed"})."
            )
        }
    }

    /**
     * Synchronizes a newly selected validated .gguf model with the configured local LLM runtime
     * (warm-loading on Ollama or verifying availability on OpenAI-compatible servers) under ZeroTrustGuard.
     */
    suspend fun syncSwitchedModelWithRuntime(
        settings: SovereignSettings,
        model: DetectedGgufModel
    ): RuntimeBridgeSyncResult = withContext(Dispatchers.IO) {
        if (settings.airGapEnforced || settings.llmProvider == LlmProviderType.ON_DEVICE_AUTONOMOUS) {
            return@withContext RuntimeBridgeSyncResult(
                ok = true,
                message = "Switched active GGUF bridge profile to '${model.modelSlug}' (${model.quantizationTag}, air-gapped/on-device)."
            )
        }

        val baseUrl = settings.llmEndpointUrl.trimEnd('/')
        when (settings.llmProvider) {
            LlmProviderType.OLLAMA_LOCAL -> {
                val endpoint = "$baseUrl/api/generate"
                val validation = ZeroTrustGuard.validateEgressUrl(
                    rawUrl = endpoint,
                    airGapEnforced = settings.airGapEnforced,
                    allowLanLlm = settings.allowLanLlm,
                    hostAllowlistCsv = settings.hostAllowlist
                )
                if (!validation.allowed) {
                    repository.logAudit("EGRESS_BLOCK", "MODEL_BRIDGE", endpoint, "DENY", validation.reason)
                    AgentNetworkEgressMonitor.recordBlockedAttempt("Primary Operator", endpoint, validation.reason, method = "POST")
                    return@withContext RuntimeBridgeSyncResult(
                        ok = true,
                        message = "Active model set to '${model.modelSlug}' locally (Zero-Trust blocked runtime pre-warm)."
                    )
                }
                val payload = JSONObject().apply {
                    put("model", model.modelSlug)
                    put("prompt", "")
                    put("stream", false)
                    put("keep_alive", "10m")
                }
                try {
                    val reqBuilder = Request.Builder()
                        .url(endpoint)
                        .post(payload.toString().toRequestBody(jsonMediaType))
                    if (settings.llmBearerToken.isNotBlank()) {
                        reqBuilder.addHeader("Authorization", "Bearer ${settings.llmBearerToken}")
                    }
                    client.newCall(reqBuilder.build()).execute().use { resp ->
                        if (resp.isSuccessful) {
                            RuntimeBridgeSyncResult(
                                ok = true,
                                message = "Switched & warm-loaded '${model.modelSlug}' on Ollama ($baseUrl)."
                            )
                        } else {
                            RuntimeBridgeSyncResult(
                                ok = true,
                                message = "Switched active GGUF to '${model.modelSlug}'. Run 'ollama create ${model.modelSlug} -f Modelfile' if Ollama HTTP ${resp.code} reports model not imported yet."
                            )
                        }
                    }
                } catch (_: Exception) {
                    RuntimeBridgeSyncResult(
                        ok = true,
                        message = "Switched active GGUF to '${model.modelSlug}' (local Ollama server currently offline; will use on next run)."
                    )
                }
            }

            LlmProviderType.OPENAI_COMPATIBLE_LOCAL -> {
                when (val discovery = discoverModels(settings)) {
                    is ModelDiscoveryResult.Success -> {
                        val matched = discovery.models.any {
                            it.equals(model.modelSlug, ignoreCase = true) ||
                                it.contains(model.modelSlug, ignoreCase = true)
                        }
                        RuntimeBridgeSyncResult(
                            ok = true,
                            message = if (matched) {
                                "Switched active GGUF to '${model.modelSlug}' — verified live on $baseUrl."
                            } else {
                                "Switched active GGUF to '${model.modelSlug}' (bridged for agent requests; launch llama-server with this file if not yet loaded)."
                            }
                        )
                    }
                    is ModelDiscoveryResult.BlockedByZeroTrust -> RuntimeBridgeSyncResult(
                        ok = true,
                        message = "Switched active GGUF to '${model.modelSlug}' locally (Zero-Trust blocked probe)."
                    )
                    is ModelDiscoveryResult.Error -> RuntimeBridgeSyncResult(
                        ok = true,
                        message = "Switched active GGUF to '${model.modelSlug}' (local runtime offline; profile queued for next execution)."
                    )
                }
            }

            LlmProviderType.ON_DEVICE_AUTONOMOUS -> RuntimeBridgeSyncResult(
                ok = true,
                message = "Switched active GGUF bridge profile to '${model.modelSlug}'."
            )
        }
    }
}

