package com.example.engine.ai

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale

enum class GgufSourceKind(val label: String) {
    SAF_FOLDER("Local Folder"),
    APP_VAULT("App Vault")
}

enum class GgufValidationStatus(val badge: String) {
    VALID("VERIFIED GGUF"),
    INVALID_MAGIC("INVALID MAGIC"),
    UNSUPPORTED_VERSION("UNSUPPORTED VER"),
    CORRUPT_HEADER("CORRUPT HEADER"),
    TOO_SMALL("FILE TOO SMALL"),
    UNREADABLE("UNREADABLE")
}

data class DetectedGgufModel(
    val id: String,
    val fileName: String,
    val modelSlug: String,
    val locationRef: String,
    val sourceKind: GgufSourceKind,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val status: GgufValidationStatus,
    val ggufVersion: Int = 0,
    val tensorCount: Long = 0L,
    val metadataKvCount: Long = 0L,
    val architecture: String = "",
    val declaredModelName: String = "",
    val quantizationTag: String = "GGUF-AUTO",
    val contextLengthHint: Int? = null,
    val sha256Fingerprint: String = "",
    val validationMessage: String = "",
    val recommendedRoles: List<String> = emptyList()
) {
    val isValid: Boolean get() = status == GgufValidationStatus.VALID
}

data class GgufScanResult(
    val folderLabel: String,
    val folderUri: String,
    val models: List<DetectedGgufModel>,
    val scannedAtMs: Long = System.currentTimeMillis(),
    val error: String? = null
) {
    val validCount: Int get() = models.count { it.isValid }
    val invalidCount: Int get() = models.count { !it.isValid }
}

/**
 * File system interface for detecting and validating local .gguf model files
 * across a user-selected Android SAF directory and the app-private model vault.
 * Uses zero-permission SAF APIs (Play Policy compliant) and bounded header reads.
 */
interface GgufFileSystemInterface {
    suspend fun scanFolder(
        treeUriString: String,
        folderLabel: String,
        includeAppVaultModels: Boolean = true
    ): GgufScanResult

    suspend fun validateGgufStream(
        fileName: String,
        sizeBytes: Long,
        lastModifiedMs: Long,
        locationRef: String,
        sourceKind: GgufSourceKind,
        openStream: () -> InputStream?
    ): DetectedGgufModel
}

class GgufFileSystemScanner(
    private val context: Context
) : GgufFileSystemInterface {

    private val appVaultModelsDir: File by lazy {
        File(context.filesDir, "aegis_runtime/models").apply { mkdirs() }
    }

    override suspend fun scanFolder(
        treeUriString: String,
        folderLabel: String,
        includeAppVaultModels: Boolean
    ): GgufScanResult = withContext(Dispatchers.IO) {
        val discovered = mutableListOf<DetectedGgufModel>()
        val seenRefs = mutableSetOf<String>()
        var scanError: String? = null

        // 1. Scan user-selected local folder via Android SAF DocumentTree (bounded depth = 2)
        if (treeUriString.isNotBlank()) {
            runCatching {
                val treeUri = Uri.parse(treeUriString)
                val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                scanSafDirectoryRecursive(
                    treeUri = treeUri,
                    parentDocId = rootDocId,
                    depth = 0,
                    maxDepth = 2,
                    outList = discovered,
                    seenRefs = seenRefs
                )
            }.onFailure { err ->
                scanError = "Could not read selected folder (${err.message ?: "permission expired"}). Re-select folder to restore access."
            }
        }

        // 2. Scan app-private sandbox models folder (always accessible offline)
        if (includeAppVaultModels) {
            appVaultModelsDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) }
                ?.forEach { file ->
                    val ref = file.absolutePath
                    if (seenRefs.add(ref)) {
                        val validated = validateGgufStream(
                            fileName = file.name,
                            sizeBytes = file.length(),
                            lastModifiedMs = file.lastModified(),
                            locationRef = ref,
                            sourceKind = GgufSourceKind.APP_VAULT,
                            openStream = { runCatching { file.inputStream() }.getOrNull() }
                        )
                        discovered.add(validated)
                    }
                }
        }

        val sorted = discovered.sortedWith(
            compareByDescending<DetectedGgufModel> { it.isValid }
                .thenBy { it.fileName.lowercase(Locale.US) }
        )

        GgufScanResult(
            folderLabel = folderLabel.ifBlank { "App Vault (aegis_runtime/models)" },
            folderUri = treeUriString,
            models = sorted,
            scannedAtMs = System.currentTimeMillis(),
            error = scanError
        )
    }

    private suspend fun scanSafDirectoryRecursive(
        treeUri: Uri,
        parentDocId: String,
        depth: Int,
        maxDepth: Int,
        outList: MutableList<DetectedGgufModel>,
        seenRefs: MutableSet<String>
    ) {
        if (depth > maxDepth) return
        val resolver = context.contentResolver
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else continue
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                val lastMod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L

                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (depth < maxDepth && !name.startsWith(".")) {
                        scanSafDirectoryRecursive(treeUri, docId, depth + 1, maxDepth, outList, seenRefs)
                    }
                    continue
                }

                if (!name.endsWith(".gguf", ignoreCase = true)) continue

                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val ref = docUri.toString()
                if (!seenRefs.add(ref)) continue

                val validated = validateGgufStream(
                    fileName = name,
                    sizeBytes = size,
                    lastModifiedMs = lastMod,
                    locationRef = ref,
                    sourceKind = GgufSourceKind.SAF_FOLDER,
                    openStream = { runCatching { resolver.openInputStream(docUri) }.getOrNull() }
                )
                outList.add(validated)
            }
        }
    }

    override suspend fun validateGgufStream(
        fileName: String,
        sizeBytes: Long,
        lastModifiedMs: Long,
        locationRef: String,
        sourceKind: GgufSourceKind,
        openStream: () -> InputStream?
    ): DetectedGgufModel = withContext(Dispatchers.IO) {
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(128)
        val modelSlug = normalizeModelSlug(safeName)
        val quant = detectQuantizationTag(safeName)
        val id = sha256Hex("$sourceKind:$locationRef").take(16)

        val headerBuf = ByteArray(HEADER_READ_LIMIT_BYTES)
        var bytesRead = 0
        val streamOpened = runCatching {
            openStream()?.use { input ->
                var total = 0
                while (total < headerBuf.size) {
                    val read = input.read(headerBuf, total, headerBuf.size - total)
                    if (read <= 0) break
                    total += read
                }
                bytesRead = total
                true
            } ?: false
        }.getOrDefault(false)

        if (!streamOpened) {
            return@withContext DetectedGgufModel(
                id = id,
                fileName = safeName,
                modelSlug = modelSlug,
                locationRef = locationRef,
                sourceKind = sourceKind,
                sizeBytes = sizeBytes,
                lastModifiedMs = lastModifiedMs,
                status = GgufValidationStatus.UNREADABLE,
                quantizationTag = quant,
                validationMessage = "Cannot open file stream (check folder permissions or file lock)."
            )
        }

        val effectiveSize = if (sizeBytes > 0L) sizeBytes else bytesRead.toLong()
        val fingerprint = sha256HeaderFingerprint(headerBuf, bytesRead, "$safeName:$effectiveSize")

        if (bytesRead < MIN_GGUF_HEADER_BYTES) {
            return@withContext DetectedGgufModel(
                id = id,
                fileName = safeName,
                modelSlug = modelSlug,
                locationRef = locationRef,
                sourceKind = sourceKind,
                sizeBytes = effectiveSize,
                lastModifiedMs = lastModifiedMs,
                status = GgufValidationStatus.TOO_SMALL,
                quantizationTag = quant,
                sha256Fingerprint = fingerprint,
                validationMessage = "File has only $bytesRead bytes; valid GGUF requires at least 24-byte header."
            )
        }

        val hasMagic = headerBuf[0] == 'G'.code.toByte() &&
            headerBuf[1] == 'G'.code.toByte() &&
            headerBuf[2] == 'U'.code.toByte() &&
            headerBuf[3] == 'F'.code.toByte()
        if (!hasMagic) {
            return@withContext DetectedGgufModel(
                id = id,
                fileName = safeName,
                modelSlug = modelSlug,
                locationRef = locationRef,
                sourceKind = sourceKind,
                sizeBytes = effectiveSize,
                lastModifiedMs = lastModifiedMs,
                status = GgufValidationStatus.INVALID_MAGIC,
                quantizationTag = quant,
                sha256Fingerprint = fingerprint,
                validationMessage = "Invalid header magic bytes (expected ASCII 'GGUF'). File is not a valid GGUF model."
            )
        }

        val bb = ByteBuffer.wrap(headerBuf, 0, bytesRead).order(ByteOrder.LITTLE_ENDIAN)
        bb.position(4)
        val version = bb.int
        if (version !in 1..3) {
            return@withContext DetectedGgufModel(
                id = id,
                fileName = safeName,
                modelSlug = modelSlug,
                locationRef = locationRef,
                sourceKind = sourceKind,
                sizeBytes = effectiveSize,
                lastModifiedMs = lastModifiedMs,
                status = GgufValidationStatus.UNSUPPORTED_VERSION,
                ggufVersion = version,
                quantizationTag = quant,
                sha256Fingerprint = fingerprint,
                validationMessage = "Unsupported GGUF format version ($version). Supported versions are v1–v3."
            )
        }

        val tensorCount = bb.long
        val metadataKvCount = bb.long
        if (tensorCount < 0L || tensorCount > MAX_SANE_TENSORS || metadataKvCount < 0L || metadataKvCount > MAX_SANE_KV_COUNT) {
            return@withContext DetectedGgufModel(
                id = id,
                fileName = safeName,
                modelSlug = modelSlug,
                locationRef = locationRef,
                sourceKind = sourceKind,
                sizeBytes = effectiveSize,
                lastModifiedMs = lastModifiedMs,
                status = GgufValidationStatus.CORRUPT_HEADER,
                ggufVersion = version,
                tensorCount = tensorCount,
                metadataKvCount = metadataKvCount,
                quantizationTag = quant,
                sha256Fingerprint = fingerprint,
                validationMessage = "GGUF header counts out of bounds (tensors=$tensorCount, metadataKVs=$metadataKvCount)."
            )
        }

        val parsedMeta = parseGgufMetadataSafely(bb, metadataKvCount)
        val arch = parsedMeta.architecture.ifBlank { inferArchitectureFromName(safeName) }
        val declaredName = parsedMeta.declaredName
        val roles = inferRecommendedRoles(safeName, arch, effectiveSize)
        val details = buildString {
            append("Verified GGUF v$version")
            if (arch.isNotBlank()) append(" · $arch")
            append(" · $quant · $tensorCount tensors")
            if (parsedMeta.contextLength != null) append(" · ctx ${parsedMeta.contextLength}")
        }

        DetectedGgufModel(
            id = id,
            fileName = safeName,
            modelSlug = modelSlug,
            locationRef = locationRef,
            sourceKind = sourceKind,
            sizeBytes = effectiveSize,
            lastModifiedMs = lastModifiedMs,
            status = GgufValidationStatus.VALID,
            ggufVersion = version,
            tensorCount = tensorCount,
            metadataKvCount = metadataKvCount,
            architecture = arch,
            declaredModelName = declaredName,
            quantizationTag = quant,
            contextLengthHint = parsedMeta.contextLength,
            sha256Fingerprint = fingerprint,
            validationMessage = details,
            recommendedRoles = roles
        )
    }

    private data class ParsedGgufMeta(
        val architecture: String = "",
        val declaredName: String = "",
        val contextLength: Int? = null
    )

    /**
     * Strictly bounds-checked walker over the first 64 GGUF KV metadata entries in the header buffer.
     * Extracts general.architecture, general.name, and <arch>.context_length without ever allocating
     * untrusted lengths or throwing out of bounds.
     */
    private fun parseGgufMetadataSafely(bb: ByteBuffer, kvCount: Long): ParsedGgufMeta {
        var arch = ""
        var declaredName = ""
        var contextLength: Int? = null
        val maxEntries = kvCount.coerceAtMost(64L).toInt()

        runCatching {
            for (i in 0 until maxEntries) {
                val key = readGgufString(bb, maxLen = 256) ?: break
                if (bb.remaining() < 4) break
                val valueType = bb.int
                when (valueType) {
                    GGUF_TYPE_STRING -> {
                        val strVal = readGgufString(bb, maxLen = 512) ?: break
                        when (key) {
                            "general.architecture" -> arch = strVal.trim().lowercase(Locale.US)
                            "general.name" -> declaredName = strVal.trim()
                        }
                    }
                    GGUF_TYPE_UINT32, GGUF_TYPE_INT32 -> {
                        if (bb.remaining() < 4) break
                        val v = bb.int
                        if (key.endsWith(".context_length") && v in 512..1_048_576) {
                            contextLength = v
                        }
                    }
                    GGUF_TYPE_UINT64, GGUF_TYPE_INT64 -> {
                        if (bb.remaining() < 8) break
                        val v = bb.long
                        if (key.endsWith(".context_length") && v in 512L..1_048_576L) {
                            contextLength = v.toInt()
                        }
                    }
                    GGUF_TYPE_UINT8, GGUF_TYPE_INT8, GGUF_TYPE_BOOL -> {
                        if (!skipBytes(bb, 1)) break
                    }
                    GGUF_TYPE_UINT16, GGUF_TYPE_INT16 -> {
                        if (!skipBytes(bb, 2)) break
                    }
                    GGUF_TYPE_FLOAT32 -> {
                        if (!skipBytes(bb, 4)) break
                    }
                    GGUF_TYPE_FLOAT64 -> {
                        if (!skipBytes(bb, 8)) break
                    }
                    GGUF_TYPE_ARRAY -> {
                        if (bb.remaining() < 12) break
                        val elemType = bb.int
                        val count = bb.long
                        if (count < 0L || count > 200_000L) break
                        if (!skipGgufArray(bb, elemType, count)) break
                    }
                    else -> break
                }
            }
        }
        return ParsedGgufMeta(architecture = arch, declaredName = declaredName, contextLength = contextLength)
    }

    private fun readGgufString(bb: ByteBuffer, maxLen: Int): String? {
        if (bb.remaining() < 8) return null
        val len = bb.long
        if (len < 0L || len > bb.remaining().toLong()) return null
        val intLen = len.toInt()
        if (intLen > maxLen) {
            bb.position(bb.position() + intLen)
            return ""
        }
        val bytes = ByteArray(intLen)
        bb.get(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun skipGgufArray(bb: ByteBuffer, elemType: Int, count: Long): Boolean {
        val fixedSize = when (elemType) {
            GGUF_TYPE_UINT8, GGUF_TYPE_INT8, GGUF_TYPE_BOOL -> 1L
            GGUF_TYPE_UINT16, GGUF_TYPE_INT16 -> 2L
            GGUF_TYPE_UINT32, GGUF_TYPE_INT32, GGUF_TYPE_FLOAT32 -> 4L
            GGUF_TYPE_UINT64, GGUF_TYPE_INT64, GGUF_TYPE_FLOAT64 -> 8L
            else -> -1L
        }
        if (fixedSize > 0L) {
            val total = count * fixedSize
            if (total < 0L || total > bb.remaining().toLong()) return false
            bb.position(bb.position() + total.toInt())
            return true
        }
        if (elemType == GGUF_TYPE_STRING) {
            if (count > 2048L) return false
            for (i in 0 until count.toInt()) {
                if (readGgufString(bb, maxLen = 1024) == null) return false
            }
            return true
        }
        return false
    }

    private fun skipBytes(bb: ByteBuffer, count: Int): Boolean {
        if (bb.remaining() < count) return false
        bb.position(bb.position() + count)
        return true
    }

    companion object {
        private const val MIN_GGUF_HEADER_BYTES = 24
        private const val HEADER_READ_LIMIT_BYTES = 256 * 1024
        private const val MAX_SANE_TENSORS = 500_000L
        private const val MAX_SANE_KV_COUNT = 500_000L

        private const val GGUF_TYPE_UINT8 = 0
        private const val GGUF_TYPE_INT8 = 1
        private const val GGUF_TYPE_UINT16 = 2
        private const val GGUF_TYPE_INT16 = 3
        private const val GGUF_TYPE_UINT32 = 4
        private const val GGUF_TYPE_INT32 = 5
        private const val GGUF_TYPE_FLOAT32 = 6
        private const val GGUF_TYPE_BOOL = 7
        private const val GGUF_TYPE_STRING = 8
        private const val GGUF_TYPE_ARRAY = 9
        private const val GGUF_TYPE_UINT64 = 10
        private const val GGUF_TYPE_INT64 = 11
        private const val GGUF_TYPE_FLOAT64 = 12

        fun normalizeModelSlug(fileName: String): String =
            fileName.substringBeforeLast('.')
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9._-]+"), "-")
                .trim('-')
                .take(56)
                .ifBlank { "local-gguf-model" }

        fun detectQuantizationTag(name: String): String {
            val upper = name.uppercase(Locale.US)
            val candidates = listOf(
                "Q2_K", "Q3_K_S", "Q3_K_M", "Q3_K_L",
                "Q4_0", "Q4_K_S", "Q4_K_M",
                "Q5_0", "Q5_K_S", "Q5_K_M",
                "Q6_K", "Q8_0", "IQ2_XS", "IQ3_XXS", "IQ4_NL", "IQ4_XS",
                "FP16", "F16", "BF16", "F32"
            )
            return candidates.firstOrNull { upper.contains(it) } ?: "GGUF-AUTO"
        }

        private fun inferArchitectureFromName(name: String): String {
            val lower = name.lowercase(Locale.US)
            return when {
                lower.contains("qwen") -> "qwen2"
                lower.contains("deepseek") -> "deepseek2"
                lower.contains("llama") -> "llama"
                lower.contains("mistral") || lower.contains("mixtral") -> "mistral"
                lower.contains("gemma") -> "gemma"
                lower.contains("phi") -> "phi3"
                lower.contains("starcoder") -> "starcoder2"
                lower.contains("codestral") -> "codestral"
                else -> "gguf"
            }
        }

        private fun inferRecommendedRoles(name: String, arch: String, sizeBytes: Long): List<String> {
            val lower = "${name.lowercase(Locale.US)} $arch"
            val roles = mutableListOf<String>()
            if (lower.contains("coder") || lower.contains("code") || lower.contains("starcoder") || lower.contains("codestral")) {
                roles.add("CODE")
            }
            if (lower.contains("r1") || lower.contains("think") || lower.contains("reason") || lower.contains("qwq")) {
                roles.add("REASONING")
            }
            if (lower.contains("instruct") || lower.contains("chat")) {
                roles.add("CHAT")
            }
            if (sizeBytes in 1..(2_500_000_000L) || lower.contains("1.5b") || lower.contains("3b") || lower.contains("mini")) {
                roles.add("FAST")
            }
            if (roles.isEmpty()) roles.add("GENERAL")
            return roles
        }

        private fun sha256Hex(input: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            return md.digest(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        }

        private fun sha256HeaderFingerprint(buf: ByteArray, len: Int, salt: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            if (len > 0) md.update(buf, 0, len.coerceAtMost(65_536))
            md.update(salt.toByteArray(Charsets.UTF_8))
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
