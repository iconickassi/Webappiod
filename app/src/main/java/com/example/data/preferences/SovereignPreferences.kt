package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.CornerStyleOption
import com.example.ui.theme.CustomColorPresetSlot
import com.example.ui.theme.DesignCustomization
import com.example.ui.theme.PlatformFontOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sovereignDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aegis_sovereign_prefs_v2"
)

enum class LlmProviderType(val displayName: String, val subtitle: String) {
    ON_DEVICE_AUTONOMOUS(
        "On-Device Sovereign Engine",
        "100% air-gapped offline Operator synthesis (no cloud telemetry)"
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

enum class ReasoningEffortLevel(val label: String, val description: String) {
    LOW("Low", "Fast direct synthesis with concise reasoning trace"),
    MEDIUM("Medium", "Balanced multi-step reasoning and verification"),
    HIGH("High", "Deep architectural planning & full verification trace"),
    MAX_DEEP_TRACE("Max Deep Trace", "Full chain-of-thought, delegation & tool tracing on every call")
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
    val editorFontSizeSp: Int = 11,
    val wordWrap: Boolean = false,
    val autoApplyAgentPatches: Boolean = true,
    val activeAccountId: Long = 1L,
    val githubToken: String = "",
    val githubDefaultOwner: String = "",
    val allowGithubEgress: Boolean = false,
    val webhookDeployUrl: String = "",
    val design: DesignCustomization = DesignCustomization(),
    val customColorPresets: List<CustomColorPresetSlot> = CustomColorPresetSlot.emptySlots(),
    val autoSaveOnChange: Boolean = true,
    val autoSaveDebounceMs: Long = 800L,
    // Heavy AI Customization & Master System Prompting
    val masterSystemPrompt: String = DEFAULT_MASTER_SYSTEM_PROMPT,
    val temperature: Float = 0.25f,
    val topP: Float = 0.90f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.10f,
    val contextWindowTokens: Int = 16384,
    val maxOutputTokens: Int = 4096,
    val gpuOffloadLayers: Int = 32,
    val cpuThreads: Int = 6,
    val deterministicSeed: Int = -1,
    val fullThinkingEnabled: Boolean = true,
    val reasoningEffort: ReasoningEffortLevel = ReasoningEffortLevel.MAX_DEEP_TRACE,
    val activeGgufModelName: String = "",
    val activeGgufLocalPath: String = "",
    val ggufFolderUri: String = "",
    val ggufFolderLabel: String = "App Vault (aegis_runtime/models)",
    val ggufAutoSwitchDuringAgent: Boolean = false,
    // Full Tracing & 6-Hour Auto-Export Backup Settings
    val autoBackupEnabled: Boolean = true,
    val backupIntervalHours: Int = 6,
    val backupEmailRecipient: String = "iconickass@proton.me",
    val backupEmailRelayUrl: String = "",
    val backupEmailRelayToken: String = "",
    val allowEmailRelayEgress: Boolean = false,
    val samsungBackupFolderUri: String = "",
    val samsungBackupFolderLabel: String = "Documents/AegisBackups (App Vault)",
    // Sovereign Secure Vault Login & Lock Policy
    val vaultLockEnabled: Boolean = false,
    val vaultOperatorName: String = "Sovereign Commander",
    val vaultPassphraseSalt: String = "",
    val vaultPassphraseHash: String = "",
    val vaultAutoLockOnBackground: Boolean = true,
    val vaultDeviceCredentialEnabled: Boolean = true,
    val biometricGateAppEntry: Boolean = false,
    val biometricGateSensitiveSettings: Boolean = true,
    // Per-project opt-in choices for GitHub Actions Android APK Auto-Build workflow ("ENABLED" / "DECLINED")
    val projectApkWorkflowChoices: Map<Long, String> = emptyMap(),
    // Zero-Touch First-Launch Auto-Setup State
    val firstLaunchAutoSetupComplete: Boolean = false,
    val autoSetupCompletedAtMs: Long = 0L,
    // OMa — Agentic Operations Manager & Notification System
    val omaEnabled: Boolean = true,
    val omaPersonaName: String = "OMa",
    val omaAutonomyMode: String = "FULL_AUTONOMOUS", // FULL_AUTONOMOUS, SUPERVISED, ADVISORY
    val omaSystemDirective: String = DEFAULT_OMA_DIRECTIVE,
    val omaAutoMemoryExtraction: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val notifyOnOmaActions: Boolean = true,
    val notifyOnSecurityAlerts: Boolean = true,
    val notifyOnBackups: Boolean = true,
    val notifyOnTaskComplete: Boolean = true,
    val notifyOnCriticalErrors: Boolean = true,
    val notifyOnManualInput: Boolean = true,
    // Platform-Wide Save Checkpoint Telemetry
    val lastPlatformSaveAtMs: Long = 0L,
    val lastPlatformSaveSummary: String = ""
) {
    companion object {
        const val DEFAULT_MASTER_SYSTEM_PROMPT =
            "You are the sovereign Primary Operator inside Aegis Enterprise IDE. " +
                "Write complete, production-ready, zero-trust code in any requested language with zero third-party telemetry or hardcoded secrets. " +
                "Always emit full behind-the-scenes reasoning inside <think>...</think> blocks before final file patches."

        const val DEFAULT_OMA_DIRECTIVE =
            "You are OMa, the autonomous Operations Manager overseeing all workspaces, specialist agents, encrypted Git accounts, templates, backups, and zero-trust security gates for this single sovereign user. " +
                "Translate plain-English instructions into verified internal operations, maintain persistent memory across sessions, and report concise executive receipts."
    }
}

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
        val ACTIVE_ACCOUNT_ID = longPreferencesKey("active_account_id")
        val GITHUB_TOKEN = stringPreferencesKey("github_pat_token")
        val GITHUB_OWNER = stringPreferencesKey("github_default_owner")
        val ALLOW_GITHUB = booleanPreferencesKey("allow_github_egress")
        val WEBHOOK_URL = stringPreferencesKey("webhook_deploy_url")
        val DESIGN_PRIMARY = stringPreferencesKey("design_primary_hex")
        val DESIGN_SECONDARY = stringPreferencesKey("design_secondary_hex")
        val DESIGN_CANVAS = stringPreferencesKey("design_canvas_hex")
        val DESIGN_SURFACE = stringPreferencesKey("design_surface_hex")
        val DESIGN_ACCENT = stringPreferencesKey("design_accent_hex")
        val DESIGN_FONT = stringPreferencesKey("design_font_option")
        val DESIGN_CORNERS = stringPreferencesKey("design_corner_option")
        val DESIGN_FONT_SIZE = intPreferencesKey("design_font_size_sp")
        val CUSTOM_PRESET_0 = stringPreferencesKey("custom_color_preset_0")
        val CUSTOM_PRESET_1 = stringPreferencesKey("custom_color_preset_1")
        val CUSTOM_PRESET_2 = stringPreferencesKey("custom_color_preset_2")
        val CUSTOM_PRESET_3 = stringPreferencesKey("custom_color_preset_3")
        val AUTO_SAVE_ON_CHANGE = booleanPreferencesKey("auto_save_on_change")
        val AUTO_SAVE_DEBOUNCE_MS = longPreferencesKey("auto_save_debounce_ms")
        // Heavy AI Controls
        val MASTER_SYS_PROMPT = stringPreferencesKey("ai_master_system_prompt")
        val TEMPERATURE = floatPreferencesKey("ai_temperature")
        val TOP_P = floatPreferencesKey("ai_top_p")
        val TOP_K = intPreferencesKey("ai_top_k")
        val REPEAT_PENALTY = floatPreferencesKey("ai_repeat_penalty")
        val CONTEXT_WINDOW = intPreferencesKey("ai_context_window")
        val MAX_OUTPUT_TOKENS = intPreferencesKey("ai_max_output_tokens")
        val GPU_LAYERS = intPreferencesKey("ai_gpu_layers")
        val CPU_THREADS = intPreferencesKey("ai_cpu_threads")
        val DETERMINISTIC_SEED = intPreferencesKey("ai_deterministic_seed")
        val FULL_THINKING = booleanPreferencesKey("ai_full_thinking_enabled")
        val REASONING_EFFORT = stringPreferencesKey("ai_reasoning_effort")
        val ACTIVE_GGUF_NAME = stringPreferencesKey("ai_active_gguf_name")
        val ACTIVE_GGUF_PATH = stringPreferencesKey("ai_active_gguf_path")
        val GGUF_FOLDER_URI = stringPreferencesKey("ai_gguf_folder_uri")
        val GGUF_FOLDER_LABEL = stringPreferencesKey("ai_gguf_folder_label")
        val GGUF_AUTO_SWITCH = booleanPreferencesKey("ai_gguf_auto_switch")
        // 6-Hour Trace & Backup Export
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("backup_auto_enabled")
        val BACKUP_INTERVAL_HOURS = intPreferencesKey("backup_interval_hours")
        val BACKUP_EMAIL = stringPreferencesKey("backup_email_recipient")
        val BACKUP_RELAY_URL = stringPreferencesKey("backup_email_relay_url")
        val BACKUP_RELAY_TOKEN = stringPreferencesKey("backup_email_relay_token")
        val ALLOW_EMAIL_RELAY = booleanPreferencesKey("backup_allow_email_relay")
        val SAMSUNG_FOLDER_URI = stringPreferencesKey("backup_samsung_folder_uri")
        val SAMSUNG_FOLDER_LABEL = stringPreferencesKey("backup_samsung_folder_label")
        // Sovereign Secure Vault Login
        val VAULT_LOCK_ENABLED = booleanPreferencesKey("vault_lock_enabled")
        val VAULT_OPERATOR_NAME = stringPreferencesKey("vault_operator_name")
        val VAULT_PASS_SALT = stringPreferencesKey("vault_pass_salt")
        val VAULT_PASS_HASH = stringPreferencesKey("vault_pass_hash")
        val VAULT_AUTO_LOCK_BG = booleanPreferencesKey("vault_auto_lock_bg")
        val VAULT_DEVICE_CRED = booleanPreferencesKey("vault_device_cred")
        val BIOMETRIC_APP_ENTRY = booleanPreferencesKey("biometric_gate_app_entry")
        val BIOMETRIC_SENSITIVE_SETTINGS = booleanPreferencesKey("biometric_gate_sensitive_settings")
        val PROJECT_APK_WORKFLOW_CHOICES = stringPreferencesKey("project_apk_workflow_choices")
        // Zero-Touch First-Launch Auto-Setup
        val AUTO_SETUP_COMPLETE = booleanPreferencesKey("auto_setup_complete")
        val AUTO_SETUP_AT_MS = longPreferencesKey("auto_setup_at_ms")
        // OMa Operations Manager & Notifications
        val OMA_ENABLED = booleanPreferencesKey("oma_enabled")
        val OMA_PERSONA_NAME = stringPreferencesKey("oma_persona_name")
        val OMA_AUTONOMY_MODE = stringPreferencesKey("oma_autonomy_mode")
        val OMA_SYSTEM_DIRECTIVE = stringPreferencesKey("oma_system_directive")
        val OMA_AUTO_MEMORY = booleanPreferencesKey("oma_auto_memory")
        val NOTIF_ENABLED = booleanPreferencesKey("notif_enabled")
        val NOTIF_OMA_ACTIONS = booleanPreferencesKey("notif_oma_actions")
        val NOTIF_SECURITY = booleanPreferencesKey("notif_security")
        val NOTIF_BACKUPS = booleanPreferencesKey("notif_backups")
        val NOTIF_TASK_COMPLETE = booleanPreferencesKey("notif_task_complete")
        val NOTIF_CRITICAL_ERRORS = booleanPreferencesKey("notif_critical_errors")
        val NOTIF_MANUAL_INPUT = booleanPreferencesKey("notif_manual_input")
        val LAST_PLATFORM_SAVE_MS = longPreferencesKey("last_platform_save_ms")
        val LAST_PLATFORM_SAVE_SUMMARY = stringPreferencesKey("last_platform_save_summary")
    }

    val settingsFlow: Flow<SovereignSettings> = context.sovereignDataStore.data.map { prefs ->
        val providerName = prefs[Keys.LLM_PROVIDER] ?: LlmProviderType.ON_DEVICE_AUTONOMOUS.name
        val provider = LlmProviderType.entries.find { it.name == providerName }
            ?: LlmProviderType.ON_DEVICE_AUTONOMOUS

        val fontOption = PlatformFontOption.entries.find { it.name == prefs[Keys.DESIGN_FONT] }
            ?: PlatformFontOption.TIMES_NEW_ROMAN
        val cornerStyle = CornerStyleOption.entries.find { it.name == prefs[Keys.DESIGN_CORNERS] }
            ?: CornerStyleOption.ROUNDED
        val effort = ReasoningEffortLevel.entries.find { it.name == prefs[Keys.REASONING_EFFORT] }
            ?: ReasoningEffortLevel.MAX_DEEP_TRACE
        val customPresets = listOf(
            CustomColorPresetSlot.fromJsonString(0, prefs[Keys.CUSTOM_PRESET_0]),
            CustomColorPresetSlot.fromJsonString(1, prefs[Keys.CUSTOM_PRESET_1]),
            CustomColorPresetSlot.fromJsonString(2, prefs[Keys.CUSTOM_PRESET_2]),
            CustomColorPresetSlot.fromJsonString(3, prefs[Keys.CUSTOM_PRESET_3])
        )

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
            editorFontSizeSp = (prefs[Keys.FONT_SIZE] ?: 11).coerceIn(9, 22),
            wordWrap = prefs[Keys.WORD_WRAP] ?: false,
            autoApplyAgentPatches = prefs[Keys.AUTO_APPLY] ?: true,
            activeAccountId = prefs[Keys.ACTIVE_ACCOUNT_ID] ?: 1L,
            githubToken = prefs[Keys.GITHUB_TOKEN] ?: "",
            githubDefaultOwner = prefs[Keys.GITHUB_OWNER] ?: "",
            allowGithubEgress = prefs[Keys.ALLOW_GITHUB] ?: false,
            webhookDeployUrl = prefs[Keys.WEBHOOK_URL] ?: "",
            design = DesignCustomization(
                primaryHex = prefs[Keys.DESIGN_PRIMARY] ?: "#E5E7EB",
                secondaryHex = prefs[Keys.DESIGN_SECONDARY] ?: "#9CA3AF",
                canvasHex = prefs[Keys.DESIGN_CANVAS] ?: "#0B0D10",
                surfaceHex = prefs[Keys.DESIGN_SURFACE] ?: "#14171D",
                accentHex = prefs[Keys.DESIGN_ACCENT] ?: "#D1D5DB",
                fontOption = fontOption,
                cornerStyle = cornerStyle,
                fontSizeSp = (prefs[Keys.DESIGN_FONT_SIZE] ?: 11).coerceIn(9, 18)
            ),
            customColorPresets = customPresets,
            autoSaveOnChange = prefs[Keys.AUTO_SAVE_ON_CHANGE] ?: true,
            autoSaveDebounceMs = (prefs[Keys.AUTO_SAVE_DEBOUNCE_MS] ?: 800L).coerceIn(250L, 5000L),
            masterSystemPrompt = prefs[Keys.MASTER_SYS_PROMPT] ?: SovereignSettings.DEFAULT_MASTER_SYSTEM_PROMPT,
            temperature = (prefs[Keys.TEMPERATURE] ?: 0.25f).coerceIn(0f, 2f),
            topP = (prefs[Keys.TOP_P] ?: 0.90f).coerceIn(0.05f, 1f),
            topK = (prefs[Keys.TOP_K] ?: 40).coerceIn(1, 100),
            repeatPenalty = (prefs[Keys.REPEAT_PENALTY] ?: 1.10f).coerceIn(1.0f, 1.5f),
            contextWindowTokens = (prefs[Keys.CONTEXT_WINDOW] ?: 16384).coerceIn(2048, 131072),
            maxOutputTokens = (prefs[Keys.MAX_OUTPUT_TOKENS] ?: 4096).coerceIn(256, 32768),
            gpuOffloadLayers = (prefs[Keys.GPU_LAYERS] ?: 32).coerceIn(0, 99),
            cpuThreads = (prefs[Keys.CPU_THREADS] ?: 6).coerceIn(1, 16),
            deterministicSeed = prefs[Keys.DETERMINISTIC_SEED] ?: -1,
            fullThinkingEnabled = prefs[Keys.FULL_THINKING] ?: true,
            reasoningEffort = effort,
            activeGgufModelName = prefs[Keys.ACTIVE_GGUF_NAME] ?: "",
            activeGgufLocalPath = prefs[Keys.ACTIVE_GGUF_PATH] ?: "",
            ggufFolderUri = prefs[Keys.GGUF_FOLDER_URI] ?: "",
            ggufFolderLabel = prefs[Keys.GGUF_FOLDER_LABEL]?.ifBlank { "App Vault (aegis_runtime/models)" } ?: "App Vault (aegis_runtime/models)",
            ggufAutoSwitchDuringAgent = prefs[Keys.GGUF_AUTO_SWITCH] ?: false,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: true,
            backupIntervalHours = (prefs[Keys.BACKUP_INTERVAL_HOURS] ?: 6).coerceIn(1, 24),
            backupEmailRecipient = prefs[Keys.BACKUP_EMAIL]?.ifBlank { "iconickass@proton.me" } ?: "iconickass@proton.me",
            backupEmailRelayUrl = prefs[Keys.BACKUP_RELAY_URL] ?: "",
            backupEmailRelayToken = prefs[Keys.BACKUP_RELAY_TOKEN] ?: "",
            allowEmailRelayEgress = prefs[Keys.ALLOW_EMAIL_RELAY] ?: false,
            samsungBackupFolderUri = prefs[Keys.SAMSUNG_FOLDER_URI] ?: "",
            samsungBackupFolderLabel = prefs[Keys.SAMSUNG_FOLDER_LABEL] ?: "Documents/AegisBackups (App Vault)",
            vaultLockEnabled = prefs[Keys.VAULT_LOCK_ENABLED] ?: false,
            vaultOperatorName = prefs[Keys.VAULT_OPERATOR_NAME]?.ifBlank { "Sovereign Commander" } ?: "Sovereign Commander",
            vaultPassphraseSalt = prefs[Keys.VAULT_PASS_SALT] ?: "",
            vaultPassphraseHash = prefs[Keys.VAULT_PASS_HASH] ?: "",
            vaultAutoLockOnBackground = prefs[Keys.VAULT_AUTO_LOCK_BG] ?: true,
            vaultDeviceCredentialEnabled = prefs[Keys.VAULT_DEVICE_CRED] ?: true,
            biometricGateAppEntry = prefs[Keys.BIOMETRIC_APP_ENTRY] ?: false,
            biometricGateSensitiveSettings = prefs[Keys.BIOMETRIC_SENSITIVE_SETTINGS] ?: true,
            projectApkWorkflowChoices = decodeWorkflowChoices(prefs[Keys.PROJECT_APK_WORKFLOW_CHOICES]),
            firstLaunchAutoSetupComplete = prefs[Keys.AUTO_SETUP_COMPLETE] ?: false,
            autoSetupCompletedAtMs = prefs[Keys.AUTO_SETUP_AT_MS] ?: 0L,
            omaEnabled = prefs[Keys.OMA_ENABLED] ?: true,
            omaPersonaName = prefs[Keys.OMA_PERSONA_NAME]?.ifBlank { "OMa" } ?: "OMa",
            omaAutonomyMode = prefs[Keys.OMA_AUTONOMY_MODE]?.ifBlank { "FULL_AUTONOMOUS" } ?: "FULL_AUTONOMOUS",
            omaSystemDirective = prefs[Keys.OMA_SYSTEM_DIRECTIVE]?.ifBlank { SovereignSettings.DEFAULT_OMA_DIRECTIVE }
                ?: SovereignSettings.DEFAULT_OMA_DIRECTIVE,
            omaAutoMemoryExtraction = prefs[Keys.OMA_AUTO_MEMORY] ?: true,
            notificationsEnabled = prefs[Keys.NOTIF_ENABLED] ?: true,
            notifyOnOmaActions = prefs[Keys.NOTIF_OMA_ACTIONS] ?: true,
            notifyOnSecurityAlerts = prefs[Keys.NOTIF_SECURITY] ?: true,
            notifyOnBackups = prefs[Keys.NOTIF_BACKUPS] ?: true,
            notifyOnTaskComplete = prefs[Keys.NOTIF_TASK_COMPLETE] ?: true,
            notifyOnCriticalErrors = prefs[Keys.NOTIF_CRITICAL_ERRORS] ?: true,
            notifyOnManualInput = prefs[Keys.NOTIF_MANUAL_INPUT] ?: true,
            lastPlatformSaveAtMs = prefs[Keys.LAST_PLATFORM_SAVE_MS] ?: 0L,
            lastPlatformSaveSummary = prefs[Keys.LAST_PLATFORM_SAVE_SUMMARY] ?: ""
        )
    }

    suspend fun getSettingsOnce(): SovereignSettings = settingsFlow.first()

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

    suspend fun updateHeavyAiControls(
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
    ) {
        context.sovereignDataStore.edit {
            it[Keys.MASTER_SYS_PROMPT] = masterSystemPrompt.trim().ifBlank { SovereignSettings.DEFAULT_MASTER_SYSTEM_PROMPT }
            it[Keys.TEMPERATURE] = temperature.coerceIn(0f, 2f)
            it[Keys.TOP_P] = topP.coerceIn(0.05f, 1f)
            it[Keys.TOP_K] = topK.coerceIn(1, 100)
            it[Keys.REPEAT_PENALTY] = repeatPenalty.coerceIn(1.0f, 1.5f)
            it[Keys.CONTEXT_WINDOW] = contextWindowTokens.coerceIn(2048, 131072)
            it[Keys.MAX_OUTPUT_TOKENS] = maxOutputTokens.coerceIn(256, 32768)
            it[Keys.GPU_LAYERS] = gpuOffloadLayers.coerceIn(0, 99)
            it[Keys.CPU_THREADS] = cpuThreads.coerceIn(1, 16)
            it[Keys.DETERMINISTIC_SEED] = deterministicSeed
            it[Keys.FULL_THINKING] = fullThinkingEnabled
            it[Keys.REASONING_EFFORT] = reasoningEffort.name
        }
    }

    suspend fun updateActiveGgufModel(modelName: String, localPath: String) {
        context.sovereignDataStore.edit {
            it[Keys.ACTIVE_GGUF_NAME] = modelName.trim()
            it[Keys.ACTIVE_GGUF_PATH] = localPath.trim()
            if (modelName.isNotBlank()) {
                it[Keys.LLM_MODEL] = modelName.trim()
            }
        }
    }

    suspend fun updateGgufFolder(uriString: String, displayLabel: String) {
        context.sovereignDataStore.edit {
            it[Keys.GGUF_FOLDER_URI] = uriString.trim()
            it[Keys.GGUF_FOLDER_LABEL] = displayLabel.trim().ifBlank { "App Vault (aegis_runtime/models)" }
        }
    }

    suspend fun updateGgufAutoSwitch(enabled: Boolean) {
        context.sovereignDataStore.edit {
            it[Keys.GGUF_AUTO_SWITCH] = enabled
        }
    }

    suspend fun updateBackupScheduleConfig(
        autoBackupEnabled: Boolean,
        intervalHours: Int,
        emailRecipient: String,
        emailRelayUrl: String,
        emailRelayToken: String,
        allowEmailRelayEgress: Boolean
    ) {
        context.sovereignDataStore.edit {
            it[Keys.AUTO_BACKUP_ENABLED] = autoBackupEnabled
            it[Keys.BACKUP_INTERVAL_HOURS] = intervalHours.coerceIn(1, 24)
            it[Keys.BACKUP_EMAIL] = emailRecipient.trim().ifBlank { "iconickass@proton.me" }
            it[Keys.BACKUP_RELAY_URL] = emailRelayUrl.trim()
            it[Keys.BACKUP_RELAY_TOKEN] = emailRelayToken.trim()
            it[Keys.ALLOW_EMAIL_RELAY] = allowEmailRelayEgress
        }
    }

    suspend fun updateSamsungBackupFolder(uriString: String, displayLabel: String) {
        context.sovereignDataStore.edit {
            it[Keys.SAMSUNG_FOLDER_URI] = uriString.trim()
            it[Keys.SAMSUNG_FOLDER_LABEL] = displayLabel.trim().ifBlank { "Dedicated Samsung Folder" }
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

    suspend fun updateActiveAccount(accountId: Long) {
        context.sovereignDataStore.edit { it[Keys.ACTIVE_ACCOUNT_ID] = accountId }
    }

    suspend fun updateGithubConfig(token: String, defaultOwner: String, allowEgress: Boolean) {
        context.sovereignDataStore.edit {
            it[Keys.GITHUB_TOKEN] = token.trim()
            it[Keys.GITHUB_OWNER] = defaultOwner.trim()
            it[Keys.ALLOW_GITHUB] = allowEgress
        }
    }

    suspend fun updateWebhookDeployUrl(url: String) {
        context.sovereignDataStore.edit { it[Keys.WEBHOOK_URL] = url.trim() }
    }

    suspend fun updateDesignCustomization(design: DesignCustomization) {
        context.sovereignDataStore.edit {
            it[Keys.DESIGN_PRIMARY] = DesignCustomization.normalizeHexOrDefault(design.primaryHex, "#E5E7EB")
            it[Keys.DESIGN_SECONDARY] = DesignCustomization.normalizeHexOrDefault(design.secondaryHex, "#9CA3AF")
            it[Keys.DESIGN_CANVAS] = DesignCustomization.normalizeHexOrDefault(design.canvasHex, "#0B0D10")
            it[Keys.DESIGN_SURFACE] = DesignCustomization.normalizeHexOrDefault(design.surfaceHex, "#14171D")
            it[Keys.DESIGN_ACCENT] = DesignCustomization.normalizeHexOrDefault(design.accentHex, "#D1D5DB")
            it[Keys.DESIGN_FONT] = design.fontOption.name
            it[Keys.DESIGN_CORNERS] = design.cornerStyle.name
            it[Keys.DESIGN_FONT_SIZE] = design.fontSizeSp.coerceIn(9, 18)
        }
    }

    suspend fun updateAutoSaveOnChange(enabled: Boolean, debounceMs: Long) {
        context.sovereignDataStore.edit {
            it[Keys.AUTO_SAVE_ON_CHANGE] = enabled
            it[Keys.AUTO_SAVE_DEBOUNCE_MS] = debounceMs.coerceIn(250L, 5000L)
        }
    }

    suspend fun saveCustomColorPreset(slotIndex: Int, name: String, design: DesignCustomization) {
        val key = presetKeyForIndex(slotIndex) ?: return
        val normalized = design.copy(
            primaryHex = DesignCustomization.normalizeHexOrDefault(design.primaryHex, "#E5E7EB"),
            secondaryHex = DesignCustomization.normalizeHexOrDefault(design.secondaryHex, "#9CA3AF"),
            canvasHex = DesignCustomization.normalizeHexOrDefault(design.canvasHex, "#0B0D10"),
            surfaceHex = DesignCustomization.normalizeHexOrDefault(design.surfaceHex, "#14171D"),
            accentHex = DesignCustomization.normalizeHexOrDefault(design.accentHex, "#D1D5DB"),
            fontSizeSp = design.fontSizeSp.coerceIn(9, 18)
        )
        val slot = CustomColorPresetSlot(
            slotIndex = slotIndex,
            name = name.trim().ifBlank { "Preset ${slotIndex + 1}" }.take(28),
            design = normalized
        )
        context.sovereignDataStore.edit {
            it[key] = slot.toJsonString()
        }
    }

    suspend fun clearCustomColorPreset(slotIndex: Int) {
        val key = presetKeyForIndex(slotIndex) ?: return
        context.sovereignDataStore.edit {
            it.remove(key)
        }
    }

    private fun presetKeyForIndex(slotIndex: Int): Preferences.Key<String>? = when (slotIndex) {
        0 -> Keys.CUSTOM_PRESET_0
        1 -> Keys.CUSTOM_PRESET_1
        2 -> Keys.CUSTOM_PRESET_2
        3 -> Keys.CUSTOM_PRESET_3
        else -> null
    }

    suspend fun saveVaultPassphrase(
        operatorName: String,
        saltB64: String,
        hashB64: String,
        lockEnabled: Boolean
    ) {
        context.sovereignDataStore.edit {
            it[Keys.VAULT_OPERATOR_NAME] = operatorName.trim().ifBlank { "Sovereign Commander" }
            it[Keys.VAULT_PASS_SALT] = saltB64
            it[Keys.VAULT_PASS_HASH] = hashB64
            it[Keys.VAULT_LOCK_ENABLED] = lockEnabled
        }
    }

    suspend fun updateVaultLockPolicy(
        lockEnabled: Boolean,
        autoLockOnBackground: Boolean,
        deviceCredentialEnabled: Boolean
    ) {
        context.sovereignDataStore.edit {
            it[Keys.VAULT_LOCK_ENABLED] = lockEnabled
            it[Keys.VAULT_AUTO_LOCK_BG] = autoLockOnBackground
            it[Keys.VAULT_DEVICE_CRED] = deviceCredentialEnabled
        }
    }

    suspend fun updateBiometricGatePolicy(
        gateAppEntry: Boolean,
        gateSensitiveSettings: Boolean
    ) {
        context.sovereignDataStore.edit {
            it[Keys.BIOMETRIC_APP_ENTRY] = gateAppEntry
            it[Keys.BIOMETRIC_SENSITIVE_SETTINGS] = gateSensitiveSettings
        }
    }

    suspend fun setProjectApkWorkflowChoice(projectId: Long, choice: String) {
        context.sovereignDataStore.edit { prefs ->
            val map = decodeWorkflowChoices(prefs[Keys.PROJECT_APK_WORKFLOW_CHOICES]).toMutableMap()
            if (choice.isBlank()) map.remove(projectId) else map[projectId] = choice
            prefs[Keys.PROJECT_APK_WORKFLOW_CHOICES] = encodeWorkflowChoices(map)
        }
    }

    private fun decodeWorkflowChoices(raw: String?): Map<Long, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(";").mapNotNull { entry ->
            val parts = entry.split("=")
            val id = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val v = parts.getOrNull(1)?.trim().orEmpty()
            if (v.isEmpty()) null else id to v
        }.toMap()
    }

    private fun encodeWorkflowChoices(map: Map<Long, String>): String =
        map.entries.joinToString(";") { "${it.key}=${it.value}" }

    suspend fun markFirstLaunchAutoSetupComplete() {
        context.sovereignDataStore.edit {
            it[Keys.AUTO_SETUP_COMPLETE] = true
            it[Keys.AUTO_SETUP_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun updateOmaSettings(
        enabled: Boolean,
        personaName: String,
        autonomyMode: String,
        systemDirective: String,
        autoMemoryExtraction: Boolean
    ) {
        context.sovereignDataStore.edit {
            it[Keys.OMA_ENABLED] = enabled
            it[Keys.OMA_PERSONA_NAME] = personaName.trim().ifBlank { "OMa" }.take(28)
            it[Keys.OMA_AUTONOMY_MODE] = autonomyMode.trim().ifBlank { "FULL_AUTONOMOUS" }
            it[Keys.OMA_SYSTEM_DIRECTIVE] = systemDirective.trim().ifBlank { SovereignSettings.DEFAULT_OMA_DIRECTIVE }
            it[Keys.OMA_AUTO_MEMORY] = autoMemoryExtraction
        }
    }

    suspend fun updateNotificationSettings(
        notificationsEnabled: Boolean,
        notifyOnOmaActions: Boolean,
        notifyOnSecurityAlerts: Boolean,
        notifyOnBackups: Boolean,
        notifyOnTaskComplete: Boolean = true,
        notifyOnCriticalErrors: Boolean = true,
        notifyOnManualInput: Boolean = true
    ) {
        context.sovereignDataStore.edit {
            it[Keys.NOTIF_ENABLED] = notificationsEnabled
            it[Keys.NOTIF_OMA_ACTIONS] = notifyOnOmaActions
            it[Keys.NOTIF_SECURITY] = notifyOnSecurityAlerts
            it[Keys.NOTIF_BACKUPS] = notifyOnBackups
            it[Keys.NOTIF_TASK_COMPLETE] = notifyOnTaskComplete
            it[Keys.NOTIF_CRITICAL_ERRORS] = notifyOnCriticalErrors
            it[Keys.NOTIF_MANUAL_INPUT] = notifyOnManualInput
        }
    }

    suspend fun saveFullPlatformSettingsCheckpoint(
        settings: SovereignSettings,
        savedAtMs: Long,
        saveSummary: String
    ) {
        context.sovereignDataStore.edit {
            it[Keys.AIR_GAP] = settings.airGapEnforced
            it[Keys.ALLOW_LAN_LLM] = settings.allowLanLlm
            it[Keys.LLM_PROVIDER] = settings.llmProvider.name
            it[Keys.LLM_ENDPOINT] = settings.llmEndpointUrl.trim()
            it[Keys.LLM_MODEL] = settings.llmModelName.trim()
            it[Keys.HOST_ALLOWLIST] = settings.hostAllowlist.trim()
            it[Keys.WEB_PORT] = settings.webServerPort.coerceIn(1024, 65535)
            it[Keys.WEB_BIND_LAN] = settings.webServerBindLan
            it[Keys.FONT_SIZE] = settings.editorFontSizeSp.coerceIn(10, 22)
            it[Keys.WORD_WRAP] = settings.wordWrap
            it[Keys.AUTO_APPLY] = settings.autoApplyAgentPatches
            it[Keys.ACTIVE_ACCOUNT_ID] = settings.activeAccountId
            it[Keys.DESIGN_PRIMARY] = DesignCustomization.normalizeHexOrDefault(settings.design.primaryHex, "#E5E7EB")
            it[Keys.DESIGN_SECONDARY] = DesignCustomization.normalizeHexOrDefault(settings.design.secondaryHex, "#9CA3AF")
            it[Keys.DESIGN_CANVAS] = DesignCustomization.normalizeHexOrDefault(settings.design.canvasHex, "#0B0D10")
            it[Keys.DESIGN_SURFACE] = DesignCustomization.normalizeHexOrDefault(settings.design.surfaceHex, "#14171D")
            it[Keys.DESIGN_ACCENT] = DesignCustomization.normalizeHexOrDefault(settings.design.accentHex, "#D1D5DB")
            it[Keys.DESIGN_FONT] = settings.design.fontOption.name
            it[Keys.DESIGN_CORNERS] = settings.design.cornerStyle.name
            it[Keys.DESIGN_FONT_SIZE] = settings.design.fontSizeSp.coerceIn(9, 18)
            settings.customColorPresets.forEach { slot ->
                val pKey = presetKeyForIndex(slot.slotIndex)
                if (pKey != null) {
                    if (slot.design != null) it[pKey] = slot.toJsonString() else it.remove(pKey)
                }
            }
            it[Keys.AUTO_SAVE_ON_CHANGE] = settings.autoSaveOnChange
            it[Keys.AUTO_SAVE_DEBOUNCE_MS] = settings.autoSaveDebounceMs.coerceIn(250L, 5000L)
            it[Keys.BIOMETRIC_APP_ENTRY] = settings.biometricGateAppEntry
            it[Keys.BIOMETRIC_SENSITIVE_SETTINGS] = settings.biometricGateSensitiveSettings
            it[Keys.PROJECT_APK_WORKFLOW_CHOICES] = encodeWorkflowChoices(settings.projectApkWorkflowChoices)
            it[Keys.OMA_ENABLED] = settings.omaEnabled
            it[Keys.OMA_PERSONA_NAME] = settings.omaPersonaName.trim().ifBlank { "OMa" }
            it[Keys.OMA_AUTONOMY_MODE] = settings.omaAutonomyMode.trim().ifBlank { "FULL_AUTONOMOUS" }
            it[Keys.OMA_SYSTEM_DIRECTIVE] = settings.omaSystemDirective.trim().ifBlank { SovereignSettings.DEFAULT_OMA_DIRECTIVE }
            it[Keys.OMA_AUTO_MEMORY] = settings.omaAutoMemoryExtraction
            it[Keys.NOTIF_ENABLED] = settings.notificationsEnabled
            it[Keys.NOTIF_OMA_ACTIONS] = settings.notifyOnOmaActions
            it[Keys.NOTIF_SECURITY] = settings.notifyOnSecurityAlerts
            it[Keys.NOTIF_BACKUPS] = settings.notifyOnBackups
            it[Keys.NOTIF_TASK_COMPLETE] = settings.notifyOnTaskComplete
            it[Keys.NOTIF_CRITICAL_ERRORS] = settings.notifyOnCriticalErrors
            it[Keys.NOTIF_MANUAL_INPUT] = settings.notifyOnManualInput
            it[Keys.LAST_PLATFORM_SAVE_MS] = savedAtMs
            it[Keys.LAST_PLATFORM_SAVE_SUMMARY] = saveSummary.take(260)
        }
    }

    suspend fun resetToCleanProductionDefaults(preserveBackupEmail: Boolean = true) {
        val current = getSettingsOnce()
        context.sovereignDataStore.edit { prefs ->
            prefs.clear()
            if (preserveBackupEmail && current.backupEmailRecipient.isNotBlank()) {
                prefs[Keys.BACKUP_EMAIL] = current.backupEmailRecipient
            }
            prefs[Keys.AIR_GAP] = true
            prefs[Keys.FULL_THINKING] = true
            prefs[Keys.AUTO_BACKUP_ENABLED] = true
            prefs[Keys.BACKUP_INTERVAL_HOURS] = 6
            prefs[Keys.AUTO_SAVE_ON_CHANGE] = true
            prefs[Keys.AUTO_SAVE_DEBOUNCE_MS] = 800L
            prefs[Keys.AUTO_SETUP_COMPLETE] = true
            prefs[Keys.AUTO_SETUP_AT_MS] = System.currentTimeMillis()
        }
    }
}
