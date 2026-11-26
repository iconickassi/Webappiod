package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sovereignDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aegis_sovereign_prefs"
)

enum class LlmProviderType(val displayName: String, val subtitle: String) {
    ON_DEVICE_AUTONOMOUS(
        "On-Device Sovereign Engine",
        "100% air-gapped local AST & deterministic code synthesis"
    ),
    OLLAMA_LOCAL(
        "Local Ollama Runtime",
        "Connect to Termux / localhost:11434 or allowlisted LAN Ollama"
    ),
    OPENAI_COMPATIBLE_LOCAL(
        "Local OpenAI-Compatible",
        "llama.cpp server, LM Studio, vLLM, or LocalAI endpoint"
    )
}

data class SovereignSettings(
    val airGapEnforced: Boolean = true,
    val allowLanLlm: Boolean = false,
    val llmProvider: LlmProviderType = LlmProviderType.ON_DEVICE_AUTONOMOUS,
    val llmEndpointUrl: String = "http://127.0.0.1:11434",
    val llmModelName: String = "qwen2.5-coder:7b",
    val llmBearerToken: String = "",
    val hostAllowlist: String = "127.0.0.1,localhost",
    val webServerPort: Int = 8443,
    val webServerBindLan: Boolean = false,
    val editorFontSizeSp: Int = 13,
    val wordWrap: Boolean = false,
    val autoApplyAgentPatches: Boolean = false
)

class SovereignPreferencesRepository(private val context: Context) {

    private object Keys {
        val AIR_GAP = booleanPreferencesKey("air_gap_enforced")
        val ALLOW_LAN_LLM = booleanPreferencesKey("allow_lan_llm")
        val LLM_PROVIDER = stringPreferencesKey("llm_provider")
        val LLM_ENDPOINT = stringPreferencesKey("llm_endpoint")
        val LLM_MODEL = stringPreferencesKey("llm_model")
        val LLM_TOKEN = stringPreferencesKey("llm_token")
        val HOST_ALLOWLIST = stringPreferencesKey("host_allowlist")
        val WEB_PORT = intPreferencesKey("web_server_port")
        val WEB_BIND_LAN = booleanPreferencesKey("web_server_bind_lan")
        val FONT_SIZE = intPreferencesKey("editor_font_size")
        val WORD_WRAP = booleanPreferencesKey("editor_word_wrap")
        val AUTO_APPLY = booleanPreferencesKey("auto_apply_patches")
    }

    val settingsFlow: Flow<SovereignSettings> = context.sovereignDataStore.data.map { prefs ->
        val providerName = prefs[Keys.LLM_PROVIDER] ?: LlmProviderType.ON_DEVICE_AUTONOMOUS.name
        val provider = LlmProviderType.entries.find { it.name == providerName }
            ?: LlmProviderType.ON_DEVICE_AUTONOMOUS

        SovereignSettings(
            airGapEnforced = prefs[Keys.AIR_GAP] ?: true,
            allowLanLlm = prefs[Keys.ALLOW_LAN_LLM] ?: false,
            llmProvider = provider,
            llmEndpointUrl = prefs[Keys.LLM_ENDPOINT] ?: "http://127.0.0.1:11434",
            llmModelName = prefs[Keys.LLM_MODEL] ?: "qwen2.5-coder:7b",
            llmBearerToken = prefs[Keys.LLM_TOKEN] ?: "",
            hostAllowlist = prefs[Keys.HOST_ALLOWLIST] ?: "127.0.0.1,localhost",
            webServerPort = (prefs[Keys.WEB_PORT] ?: 8443).coerceIn(1024, 65535),
            webServerBindLan = prefs[Keys.WEB_BIND_LAN] ?: false,
            editorFontSizeSp = (prefs[Keys.FONT_SIZE] ?: 13).coerceIn(10, 22),
            wordWrap = prefs[Keys.WORD_WRAP] ?: false,
            autoApplyAgentPatches = prefs[Keys.AUTO_APPLY] ?: false
        )
    }

    suspend fun updateAirGap(enabled: Boolean) {
        context.sovereignDataStore.edit { it[Keys.AIR_GAP] = enabled }
    }

    suspend fun updateAllowLanLlm(enabled: Boolean) {
        context.sovereignDataStore.edit { it[Keys.ALLOW_LAN_LLM] = enabled }
    }

    suspend fun updateLlmConfig(
        provider: LlmProviderType,
        endpointUrl: String,
        modelName: String,
        bearerToken: String,
        hostAllowlist: String
    ) {
        context.sovereignDataStore.edit {
            it[Keys.LLM_PROVIDER] = provider.name
            it[Keys.LLM_ENDPOINT] = endpointUrl.trim()
            it[Keys.LLM_MODEL] = modelName.trim()
            it[Keys.LLM_TOKEN] = bearerToken.trim()
            it[Keys.HOST_ALLOWLIST] = hostAllowlist.trim()
        }
    }

    suspend fun updateWebServerConfig(port: Int, bindLan: Boolean) {
        context.sovereignDataStore.edit {
            it[Keys.WEB_PORT] = port.coerceIn(1024, 65535)
            it[Keys.WEB_BIND_LAN] = bindLan
        }
    }

    suspend fun updateEditorPrefs(fontSizeSp: Int, wordWrap: Boolean, autoApply: Boolean) {
        context.sovereignDataStore.edit {
            it[Keys.FONT_SIZE] = fontSizeSp.coerceIn(10, 22)
            it[Keys.WORD_WRAP] = wordWrap
            it[Keys.AUTO_APPLY] = autoApply
        }
    }
}
