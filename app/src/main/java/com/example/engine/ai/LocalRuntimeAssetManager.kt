package com.example.engine.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.AiTraceEventEntity
import com.example.data.local.FileSandboxManager
import com.example.data.local.LocalRuntimeAssetEntity
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.security.ZeroTrustGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale

data class RuntimeIngestionSummary(
    val assets: List<LocalRuntimeAssetEntity>,
    val activatedGguf: LocalRuntimeAssetEntity?,
    val message: String
)

/**
 * Direct local uploader & auto-setup engine for .gguf local models, .py Python tools/agents,
 * and runtime configuration scripts. Zero dynamic native code loading (Play Policy compliant):
 * parses metadata safely, stores inside app sandbox, generates ready-to-run Ollama/llama.cpp
 * integration manifests, and activates assets for all AI agents.
 */
class LocalRuntimeAssetManager(
    private val context: Context,
    private val repository: SovereignIdeRepository
) {
    private val runtimeRoot: File by lazy {
        File(context.filesDir, "aegis_runtime").apply { mkdirs() }
    }

    suspend fun ingestAndAutoSetupUris(
        accountId: Long,
        projectId: Long?,
        uris: List<Uri>,
        settings: SovereignSettings
    ): RuntimeIngestionSummary = withContext(Dispatchers.IO) {
        val created = mutableListOf<LocalRuntimeAssetEntity>()
        var activatedGguf: LocalRuntimeAssetEntity? = null
        val resolver = context.contentResolver

        uris.forEach { uri ->
            runCatching {
                runCatching {
                    resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                var rawName = "runtime_asset_${System.currentTimeMillis()}"
                var reportedSize = 0L
                resolver.query(uri, null, null, null, null)?.use { c ->
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (c.moveToFirst()) {
                        if (nameIdx >= 0) rawName = c.getString(nameIdx) ?: rawName
                        if (sizeIdx >= 0) reportedSize = c.getLong(sizeIdx)
                    }
                }

                val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)
                val ext = safeName.substringAfterLast('.', "").lowercase(Locale.US)
                val assetType = when (ext) {
                    "gguf", "ggml", "bin", "onnx" -> "GGUF_MODEL"
                    "py" -> "PYTHON_TOOL"
                    else -> "RUNTIME_SCRIPT"
                }

                when (assetType) {
                    "GGUF_MODEL" -> {
                        val headerBytes = ByteArray(65_536)
                        var headerRead = 0
                        resolver.openInputStream(uri)?.use { stream ->
                            headerRead = stream.read(headerBytes)
                        }
                        val validHeader = headerRead >= 8 &&
                            headerBytes[0] == 'G'.code.toByte() &&
                            headerBytes[1] == 'G'.code.toByte() &&
                            headerBytes[2] == 'U'.code.toByte() &&
                            headerBytes[3] == 'F'.code.toByte()
                        val ggufVersion = if (validHeader) {
                            ByteBuffer.wrap(headerBytes, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                        } else 0
                        val quantTag = detectQuantizationTag(safeName)
                        val fingerprint = sha256Prefix(headerBytes, headerRead.coerceAtLeast(0), "$safeName:$reportedSize")

                        // Copy smaller GGUF files into sandbox; reference persisted SAF URI for multi-GB weights
                        val localPath = if (reportedSize in 1..(128L * 1024L * 1024L)) {
                            val dir = File(runtimeRoot, "models").apply { mkdirs() }
                            val dest = File(dir, safeName)
                            resolver.openInputStream(uri)?.use { inp ->
                                dest.outputStream().use { out -> inp.copyTo(out) }
                            }
                            dest.absolutePath
                        } else {
                            uri.toString()
                        }

                        val modelSlug = safeName.substringBeforeLast('.').lowercase(Locale.US)
                            .replace(Regex("[^a-z0-9._-]+"), "-")
                            .take(48)
                        val sizeHuman = formatBytes(reportedSize)
                        val meta = buildString {
                            append(if (validHeader) "Verified GGUF v$ggufVersion" else "Local model weights ($ext)")
                            append(" · $quantTag · $sizeHuman")
                        }
                        val setupScript = buildGgufAutoSetupScript(
                            modelSlug = modelSlug,
                            filePath = localPath,
                            settings = settings
                        )

                        // Save Modelfile & llama.cpp startup script into active project workspace for instant execution/handoff
                        if (projectId != null) {
                            val modelfile = buildOllamaModelfile(localPath, settings)
                            ZeroTrustGuard.sanitizeRelativePath("runtime/Modelfile.$modelSlug")?.let { safePath ->
                                repository.saveFile(projectId, safePath, modelfile, actor = "RUNTIME_AUTO_SETUP")
                            }
                            ZeroTrustGuard.sanitizeRelativePath("runtime/launch_$modelSlug.sh")?.let { safePath ->
                                repository.saveFile(projectId, safePath, setupScript, actor = "RUNTIME_AUTO_SETUP")
                            }
                        }

                        val entity = LocalRuntimeAssetEntity(
                            accountId = accountId,
                            fileName = safeName,
                            assetType = "GGUF_MODEL",
                            localPath = localPath,
                            sourceUri = uri.toString(),
                            sizeBytes = reportedSize,
                            sha256 = fingerprint,
                            metadataSummary = meta,
                            detectedSymbols = "model=$modelSlug, quant=$quantTag, gguf_v=$ggufVersion",
                            generatedSetupScript = setupScript,
                            isActive = true,
                            autoConfigured = true
                        )
                        val id = repository.upsertRuntimeAsset(entity)
                        val saved = repository.activateGgufModel(accountId, id) ?: entity.copy(id = id)
                        activatedGguf = saved
                        created.add(saved)

                        repository.recordAiTrace(
                            AiTraceEventEntity(
                                accountId = accountId,
                                projectId = projectId ?: 0L,
                                sourceComponent = "RUNTIME_AUTO_SETUP",
                                agentName = "Aegis Runtime Provisioner",
                                modelName = modelSlug,
                                phase = "TOOL_EXECUTION",
                                inputPrompt = "Direct upload & auto-setup: $safeName ($sizeHuman)",
                                thinkingTrace = "1. Verified GGUF binary header (valid=$validHeader, version=$ggufVersion).\n" +
                                    "2. Detected quantization=$quantTag and computed SHA-256 fingerprint ${fingerprint.take(16)}.\n" +
                                    "3. Generated Ollama Modelfile and llama-server boot script with ctx=${settings.contextWindowTokens}, gpu_layers=${settings.gpuOffloadLayers}, threads=${settings.cpuThreads}.\n" +
                                    "4. Activated '$modelSlug' as active local model profile.",
                                outputTranscript = "Auto-configured & activated $safeName ($meta).",
                                status = "COMPLETED"
                            )
                        )
                    }

                    else -> {
                        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                        val actualSize = if (reportedSize > 0) reportedSize else bytes.size.toLong()
                        val textContent = String(bytes.take(256_000).toByteArray(), Charsets.UTF_8)
                        val sha = FileSandboxManager.sha256Hex(textContent)

                        val subDir = if (assetType == "PYTHON_TOOL") "python" else "scripts"
                        val dir = File(runtimeRoot, subDir).apply { mkdirs() }
                        val dest = File(dir, safeName)
                        dest.writeBytes(bytes)

                        val symbols = if (assetType == "PYTHON_TOOL") extractPythonSymbols(textContent) else emptyList()
                        val meta = if (assetType == "PYTHON_TOOL") {
                            "Python module · ${formatBytes(actualSize)} · ${symbols.size} callable symbol(s)"
                        } else {
                            "Runtime config/script (.$ext) · ${formatBytes(actualSize)}"
                        }
                        val hookSnippet = if (assetType == "PYTHON_TOOL") {
                            "python3 runtime_plugins/$safeName # Symbols: ${symbols.joinToString().ifBlank { "main" }}"
                        } else {
                            "# Mounted at runtime_plugins/$safeName"
                        }

                        if (projectId != null) {
                            ZeroTrustGuard.sanitizeRelativePath("runtime_plugins/$safeName")?.let { safePath ->
                                repository.saveFile(projectId, safePath, textContent, actor = "RUNTIME_AUTO_SETUP")
                            }
                        }

                        val entity = LocalRuntimeAssetEntity(
                            accountId = accountId,
                            fileName = safeName,
                            assetType = assetType,
                            localPath = dest.absolutePath,
                            sourceUri = uri.toString(),
                            sizeBytes = actualSize,
                            sha256 = sha,
                            metadataSummary = meta,
                            detectedSymbols = symbols.joinToString(", "),
                            generatedSetupScript = hookSnippet,
                            isActive = true,
                            autoConfigured = true
                        )
                        val id = repository.upsertRuntimeAsset(entity)
                        created.add(entity.copy(id = id))

                        repository.recordAiTrace(
                            AiTraceEventEntity(
                                accountId = accountId,
                                projectId = projectId ?: 0L,
                                sourceComponent = "RUNTIME_AUTO_SETUP",
                                agentName = "Aegis Runtime Provisioner",
                                modelName = settings.llmModelName,
                                phase = "TOOL_EXECUTION",
                                inputPrompt = "Direct upload & auto-integrate: $safeName",
                                thinkingTrace = "1. Sanitized filename '$safeName' and confined to local sandbox ($subDir/).\n" +
                                    "2. Computed SHA-256 ${sha.take(16)} (${formatBytes(actualSize)}).\n" +
                                    "3. Parsed symbols: ${symbols.joinToString().ifBlank { "script entrypoint" }}.\n" +
                                    "4. Mounted in runtime_plugins/$safeName and activated for Primary Operator & Workforce context.",
                                outputTranscript = "Auto-integrated & activated $safeName ($meta).",
                                status = "COMPLETED"
                            )
                        )
                    }
                }
            }
        }

        val msg = when {
            created.isEmpty() -> "No runtime files were imported."
            activatedGguf != null -> "Auto-setup complete: imported ${created.size} file(s) & activated ${activatedGguf!!.fileName}"
            else -> "Auto-setup complete: integrated & activated ${created.size} runtime file(s)"
        }
        RuntimeIngestionSummary(created, activatedGguf, msg)
    }

    private fun extractPythonSymbols(source: String): List<String> {
        val out = mutableListOf<String>()
        val fnRegex = Regex("""^\s*(?:async\s+)?def\s+([a-zA-Z_][a-zA-Z0-9_]*)\s*\(""", RegexOption.MULTILINE)
        val clsRegex = Regex("""^\s*class\s+([a-zA-Z_][a-zA-Z0-9_]*)""", RegexOption.MULTILINE)
        clsRegex.findAll(source).take(12).forEach { out.add("class ${it.groupValues[1]}") }
        fnRegex.findAll(source).take(20).forEach { out.add("def ${it.groupValues[1]}()") }
        return out
    }

    private fun detectQuantizationTag(name: String): String {
        val upper = name.uppercase(Locale.US)
        val candidates = listOf("Q2_K", "Q3_K_M", "Q3_K_L", "Q4_0", "Q4_K_S", "Q4_K_M", "Q5_K_S", "Q5_K_M", "Q6_K", "Q8_0", "IQ4_XS", "IQ3_XXS", "FP16", "F16", "BF16")
        return candidates.firstOrNull { upper.contains(it) } ?: "GGUF-AUTO"
    }

    private fun buildOllamaModelfile(modelPath: String, s: SovereignSettings): String {
        val safePrompt = s.masterSystemPrompt.replace("\"\"\"", "'")
        return """
FROM $modelPath
PARAMETER temperature ${"%.2f".format(Locale.US, s.temperature)}
PARAMETER top_p ${"%.2f".format(Locale.US, s.topP)}
PARAMETER top_k ${s.topK}
PARAMETER repeat_penalty ${"%.2f".format(Locale.US, s.repeatPenalty)}
PARAMETER num_ctx ${s.contextWindowTokens}
PARAMETER num_gpu ${s.gpuOffloadLayers}
PARAMETER num_thread ${s.cpuThreads}
SYSTEM \"\"\"$safePrompt\"\"\"
        """.trimIndent() + "\n"
    }

    private fun buildGgufAutoSetupScript(modelSlug: String, filePath: String, settings: SovereignSettings): String = """
#!/usr/bin/env bash
# Auto-generated by Aegis Sovereign IDE for $modelSlug
# Option A: Launch via llama.cpp local loopback server (Zero-Trust 127.0.0.1)
llama-server \
  --model "$filePath" \
  --host 127.0.0.1 \
  --port 8080 \
  --ctx-size ${settings.contextWindowTokens} \
  --n-gpu-layers ${settings.gpuOffloadLayers} \
  --threads ${settings.cpuThreads} \
  --temp ${"%.2f".format(Locale.US, settings.temperature)} \
  --top-p ${"%.2f".format(Locale.US, settings.topP)} \
  --top-k ${settings.topK} \
  --repeat-penalty ${"%.2f".format(Locale.US, settings.repeatPenalty)}

# Option B: Register directly with local Ollama
# ollama create $modelSlug -f runtime/Modelfile.$modelSlug && ollama run $modelSlug
    """.trimIndent() + "\n"

    private fun sha256Prefix(bytes: ByteArray, length: Int, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        if (length > 0) md.update(bytes, 0, length)
        md.update(salt.toByteArray(Charsets.UTF_8))
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1_073_741_824L -> "%.2f GB".format(Locale.US, bytes / 1_073_741_824.0)
                bytes >= 1_048_576L -> "%.1f MB".format(Locale.US, bytes / 1_048_576.0)
                bytes >= 1024L -> "%.1f KB".format(Locale.US, bytes / 1024.0)
                else -> "$bytes B"
            }
        }
    }
}
