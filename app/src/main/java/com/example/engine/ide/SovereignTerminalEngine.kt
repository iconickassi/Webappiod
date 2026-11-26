package com.example.engine.ide

import android.os.Build
import com.example.data.local.FileSandboxManager
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.security.ZeroTrustGuard

data class TerminalEntry(
    val id: Long = System.nanoTime(),
    val command: String,
    val output: String,
    val isError: Boolean = false
)

/**
 * Play-Policy compliant sandboxed local workspace command interpreter.
 * Executes real workspace file, snapshot, static analysis, and zero-trust audit operations
 * without spawning unsafe arbitrary native shell processes.
 */
class SovereignTerminalEngine(
    private val repository: SovereignIdeRepository
) {
    suspend fun execute(
        rawCommand: String,
        projectId: Long,
        settings: SovereignSettings,
        webServerUrl: String?
    ): TerminalEntry {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) {
            return TerminalEntry(command = "", output = "")
        }

        val parts = trimmed.split(Regex("\\s+"))
        val cmd = parts[0].lowercase()
        val args = parts.drop(1)

        return try {
            val output = when (cmd) {
                "help" -> """
Aegis Sovereign Workspace Shell (Sandboxed Zero-Trust Runtime)
Commands:
  ls                  List files & SHA-256 hashes in active project
  tree                Display project file tree
  cat <path>          Print file contents
  touch <path>        Create an empty file in workspace
  rm <path>           Remove file from workspace
  grep <query>        Search across all workspace files
  analyze             Run zero-trust & syntax diagnostics on all files
  format <path>       Auto-format a workspace file
  snapshot <msg>      Create cryptographic SHA-256 project snapshot
  status              Show device, air-gap & Web IDE bridge telemetry
  net-audit           Inspect active zero-trust egress policy
  uname               Show Samsung / Android runtime environment
  clear               Clear terminal scrollback
                """.trimIndent()

                "ls" -> {
                    val files = repository.getFilesOnce(projectId)
                    if (files.isEmpty()) "(empty workspace)"
                    else files.joinToString("\n") {
                        "${it.sha256.take(10)}  ${it.content.length.toString().padStart(6)}B  ${it.relativePath}"
                    }
                }

                "tree" -> {
                    val project = repository.getProjectById(projectId)
                    val files = repository.getFilesOnce(projectId)
                    buildString {
                        appendLine("${project?.name ?: "workspace"}/")
                        files.forEachIndexed { i, f ->
                            val branch = if (i == files.lastIndex) "└── " else "├── "
                            appendLine("$branch${f.relativePath} [${f.language}]")
                        }
                    }.trimEnd()
                }

                "cat" -> {
                    val path = args.firstOrNull() ?: return TerminalEntry(
                        command = trimmed, output = "Usage: cat <relative-path>", isError = true
                    )
                    val file = repository.getFileByPath(projectId, path)
                        ?: return TerminalEntry(
                            command = trimmed, output = "File not found: $path", isError = true
                        )
                    file.content
                }

                "touch" -> {
                    val path = args.firstOrNull() ?: return TerminalEntry(
                        command = trimmed, output = "Usage: touch <relative-path>", isError = true
                    )
                    val clean = ZeroTrustGuard.sanitizeRelativePath(path)
                        ?: return TerminalEntry(
                            command = trimmed, output = "Blocked unsafe path: $path", isError = true
                        )
                    val existing = repository.getFileByPath(projectId, clean)
                    if (existing != null) "File already exists: $clean"
                    else {
                        repository.saveFile(projectId, clean, "", actor = "TERMINAL")
                        "Created $clean"
                    }
                }

                "rm" -> {
                    val path = args.firstOrNull() ?: return TerminalEntry(
                        command = trimmed, output = "Usage: rm <relative-path>", isError = true
                    )
                    val existing = repository.getFileByPath(projectId, path)
                        ?: return TerminalEntry(
                            command = trimmed, output = "File not found: $path", isError = true
                        )
                    repository.deleteFile(projectId, existing.relativePath, actor = "TERMINAL")
                    "Deleted ${existing.relativePath}"
                }

                "grep" -> {
                    val query = args.joinToString(" ")
                    if (query.isBlank()) {
                        return TerminalEntry(command = trimmed, output = "Usage: grep <pattern>", isError = true)
                    }
                    val files = repository.getFilesOnce(projectId)
                    val hits = mutableListOf<String>()
                    files.forEach { file ->
                        file.content.lines().forEachIndexed { idx, line ->
                            if (line.contains(query, ignoreCase = true)) {
                                hits.add("${file.relativePath}:${idx + 1}: ${line.trim()}")
                            }
                        }
                    }
                    if (hits.isEmpty()) "No matches for '$query'." else hits.joinToString("\n")
                }

                "analyze" -> {
                    val files = repository.getFilesOnce(projectId)
                    val all = files.flatMap { CodeDiagnosticsEngine.analyzeFile(it.relativePath, it.language, it.content) }
                    if (all.isEmpty()) "✓ Zero issues across ${files.size} files. Workspace is Zero-Trust clean."
                    else all.joinToString("\n") {
                        "[${it.severity}] ${it.filePath}:${it.line} (${it.code}) ${it.message}"
                    }
                }

                "format" -> {
                    val path = args.firstOrNull() ?: return TerminalEntry(
                        command = trimmed, output = "Usage: format <relative-path>", isError = true
                    )
                    val file = repository.getFileByPath(projectId, path)
                        ?: return TerminalEntry(command = trimmed, output = "File not found: $path", isError = true)
                    val formatted = CodeDiagnosticsEngine.formatCode(file.language, file.content)
                    repository.saveFile(projectId, file.relativePath, formatted, actor = "TERMINAL_FORMAT")
                    "Formatted ${file.relativePath} (${formatted.length} chars)"
                }

                "snapshot" -> {
                    val msg = args.joinToString(" ").ifBlank { "CLI snapshot" }
                    val snap = repository.createSnapshot(projectId, msg, actor = "TERMINAL")
                    "Committed snapshot ${snap.commitHash} (${snap.fileCount} files): ${snap.message}"
                }

                "status" -> {
                    val files = repository.getFilesOnce(projectId)
                    val totalBytes = files.sumOf { it.content.toByteArray().size }
                    val combinedHash = FileSandboxManager.sha256Hex(files.joinToString { it.sha256 }).take(16)
                    """
Device:       ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})
Air-Gap:      ${if (settings.airGapEnforced) "ENFORCED (Zero Outbound)" else "LOCAL BRIDGE"}
LLM Runtime:  ${settings.llmProvider.displayName}
Web IDE URL:  ${webServerUrl ?: "OFFLINE"}
Workspace:    ${files.size} files, $totalBytes bytes, tree-hash $combinedHash
                    """.trimIndent()
                }

                "net-audit" -> """
Zero-Trust Egress Policy:
  Master Air-Gap:   ${if (settings.airGapEnforced) "ON (DENY ALL OUTBOUND)" else "OFF (ALLOWLISTED LOCAL ONLY)"}
  LAN LLM Bridge:   ${if (settings.allowLanLlm) "ENABLED" else "DISABLED"}
  Allowed Hosts:    ${settings.hostAllowlist}
  External Clouds:  HARD BLOCKED (Zero Telemetry / Zero Siphoning)
                """.trimIndent()

                "uname" -> "Aegis-Sovereign-IDE 1.0 Android/${Build.VERSION.SDK_INT} ${Build.MANUFACTURER}/${Build.MODEL}"

                "whoami" -> "sovereign-operator@local-sandbox"

                else -> return TerminalEntry(
                    command = trimmed,
                    output = "Unknown sandbox command '$cmd'. Type 'help' to see available commands.",
                    isError = true
                )
            }
            TerminalEntry(command = trimmed, output = output, isError = false)
        } catch (e: Exception) {
            TerminalEntry(command = trimmed, output = "Error: ${e.message}", isError = true)
        }
    }
}
