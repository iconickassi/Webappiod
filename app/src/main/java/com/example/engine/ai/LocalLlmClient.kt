package com.example.engine.ai

import com.example.data.preferences.LlmProviderType
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.security.ZeroTrustGuard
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
    data class Success(val text: String, val model: String) : LlmCallResult()
    data class BlockedByZeroTrust(val reason: String) : LlmCallResult()
    data class Error(val message: String) : LlmCallResult()
}

sealed class ModelDiscoveryResult {
    data class Success(val models: List<String>) : ModelDiscoveryResult()
    data class BlockedByZeroTrust(val reason: String) : ModelDiscoveryResult()
    data class Error(val message: String) : ModelDiscoveryResult()
}

/**
 * Sovereign HTTP client for local self-hosted LLM runtimes (Ollama, llama.cpp, LM Studio, LocalAI).
 * Every single outbound request is verified through ZeroTrustGuard and recorded in the local Audit Ledger.
 */
class LocalLlmClient(
    private val repository: SovereignIdeRepository
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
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
                    return@withContext ModelDiscoveryResult.Success(listOf("aegis-on-device-ast-v1"))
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
        userPrompt: String
    ): LlmCallResult = withContext(Dispatchers.IO) {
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
            return@withContext LlmCallResult.BlockedByZeroTrust(validation.reason)
        }

        repository.logAudit("EGRESS_ALLOW", "AGENT_LLM", endpoint, "ALLOW", "Model: ${settings.llmModelName}")

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            put(JSONObject().put("role", "user").put("content", userPrompt))
        }

        val payload = JSONObject().apply {
            put("model", settings.llmModelName.ifBlank { "qwen2.5-coder:7b" })
            put("messages", messages)
            put("stream", false)
            if (settings.llmProvider == LlmProviderType.OPENAI_COMPATIBLE_LOCAL) {
                put("temperature", 0.2)
            }
        }

        try {
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .post(payload.toString().toRequestBody(jsonMediaType))
            if (settings.llmBearerToken.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${settings.llmBearerToken}")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext LlmCallResult.Error(
                        "Local LLM HTTP ${response.code}: ${rawBody.take(240)}"
                    )
                }
                val root = JSONObject(rawBody)
                val content = when (settings.llmProvider) {
                    LlmProviderType.OLLAMA_LOCAL -> root.optJSONObject("message")?.optString("content").orEmpty()
                    LlmProviderType.OPENAI_COMPATIBLE_LOCAL -> {
                        root.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content")
                            .orEmpty()
                    }
                    LlmProviderType.ON_DEVICE_AUTONOMOUS -> ""
                }
                if (content.isBlank()) {
                    LlmCallResult.Error("Local LLM returned an empty completion payload.")
                } else {
                    LlmCallResult.Success(content, settings.llmModelName)
                }
            }
        } catch (e: Exception) {
            LlmCallResult.Error(
                "Local LLM server unreachable at $endpoint (${e.message ?: "connection failed"})."
            )
        }
    }
}
