package com.example.data.local

import android.content.Context
import com.example.engine.security.ZeroTrustGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Sandboxed filesystem mirror inside app-private filesDir.
 * Enforces strict path traversal containment and SHA-256 integrity hashing.
 */
class FileSandboxManager(private val context: Context) {

    private val workspacesRoot: File
        get() = File(context.filesDir, "sovereign_workspaces").apply {
            if (!exists()) mkdirs()
        }

    fun getProjectRoot(projectId: Long): File {
        val dir = File(workspacesRoot, "project_$projectId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun resolveConfinedFile(projectId: Long, relativePath: String): File {
        val clean = ZeroTrustGuard.sanitizeRelativePath(relativePath)
            ?: throw SecurityException("Invalid or unsafe workspace path: $relativePath")
        val root = getProjectRoot(projectId).canonicalFile
        val target = File(root, clean).canonicalFile
        val rootPrefix = root.path + File.separator
        if (!target.path.startsWith(rootPrefix)) {
            throw SecurityException("Path traversal blocked outside workspace sandbox.")
        }
        return target
    }

    suspend fun writeFileToSandbox(projectId: Long, relativePath: String, content: String): String =
        withContext(Dispatchers.IO) {
            val target = resolveConfinedFile(projectId, relativePath)
            target.parentFile?.mkdirs()
            target.writeText(content, Charsets.UTF_8)
            sha256Hex(content)
        }

    suspend fun deleteFileFromSandbox(projectId: Long, relativePath: String) =
        withContext(Dispatchers.IO) {
            runCatching {
                val target = resolveConfinedFile(projectId, relativePath)
                if (target.exists()) target.delete()
            }
        }

    suspend fun deleteProjectSandbox(projectId: Long) = withContext(Dispatchers.IO) {
        val root = getProjectRoot(projectId)
        root.deleteRecursively()
    }

    suspend fun deleteAllSandboxes() = withContext(Dispatchers.IO) {
        runCatching {
            workspacesRoot.deleteRecursively()
            workspacesRoot.mkdirs()
        }
    }

    suspend fun ensurePrivateRuntimeDirs() = withContext(Dispatchers.IO) {
        listOf(
            File(context.filesDir, "sovereign_workspaces"),
            File(context.filesDir, "aegis_runtime/models"),
            File(context.filesDir, "aegis_runtime/scripts"),
            File(context.filesDir, "aegis_backups")
        ).forEach { dir ->
            if (!dir.exists()) dir.mkdirs()
        }
    }

    suspend fun exportProjectToZip(
        projectName: String,
        files: List<WorkspaceFileEntity>,
        outputStream: OutputStream
    ) = withContext(Dispatchers.IO) {
        val safeRoot = projectName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "aegis_project" }
        ZipOutputStream(outputStream).use { zos ->
            files.forEach { file ->
                val cleanPath = ZeroTrustGuard.sanitizeRelativePath(file.relativePath) ?: return@forEach
                val entry = ZipEntry("$safeRoot/$cleanPath")
                zos.putNextEntry(entry)
                zos.write(file.content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
    }

    companion object {
        fun sha256Hex(text: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun detectLanguage(path: String): String {
            val fileName = path.substringAfterLast('/').lowercase()
            if (fileName == "dockerfile" || fileName.startsWith("dockerfile.")) return "docker"
            if (fileName == "makefile") return "shell"
            val ext = path.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "kt", "kts" -> "kotlin"
                "java" -> "java"
                "html", "htm" -> "html"
                "css", "scss", "sass" -> "css"
                "js", "mjs", "cjs", "jsx" -> "javascript"
                "ts", "tsx" -> "typescript"
                "py" -> "python"
                "rs" -> "rust"
                "go" -> "go"
                "c", "h", "cpp", "hpp", "cc" -> "cpp"
                "cs" -> "csharp"
                "swift" -> "swift"
                "rb" -> "ruby"
                "php" -> "php"
                "json" -> "json"
                "yaml", "yml", "toml" -> "yaml"
                "md", "markdown" -> "markdown"
                "xml", "svg" -> "xml"
                "sh", "bash", "zsh" -> "shell"
                "sql" -> "sql"
                else -> "plaintext"
            }
        }
    }
}
