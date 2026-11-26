package com.example.data.repository

import com.example.data.local.AgentRunEntity
import com.example.data.local.FileSandboxManager
import com.example.data.local.SecurityAuditEntity
import com.example.data.local.SovereignIdeDatabase
import com.example.data.local.WorkspaceFileEntity
import com.example.data.local.WorkspaceProjectEntity
import com.example.data.local.WorkspaceSnapshotEntity
import com.example.engine.security.ZeroTrustGuard
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class SovereignIdeRepository(
    private val db: SovereignIdeDatabase,
    val sandbox: FileSandboxManager
) {
    private val projectDao = db.projectDao()
    private val fileDao = db.fileDao()
    private val snapshotDao = db.snapshotDao()
    private val agentRunDao = db.agentRunDao()
    private val auditDao = db.auditDao()

    fun observeProjects(): Flow<List<WorkspaceProjectEntity>> = projectDao.observeAllProjects()

    fun observeFiles(projectId: Long): Flow<List<WorkspaceFileEntity>> =
        fileDao.observeFilesForProject(projectId)

    fun observeSnapshots(projectId: Long): Flow<List<WorkspaceSnapshotEntity>> =
        snapshotDao.observeSnapshots(projectId)

    fun observeAgentRuns(projectId: Long): Flow<List<AgentRunEntity>> =
        agentRunDao.observeRunsForProject(projectId)

    fun observeAuditLogs(): Flow<List<SecurityAuditEntity>> = auditDao.observeAuditLogs()

    suspend fun getProjectsOnce(): List<WorkspaceProjectEntity> = projectDao.getAllProjectsOnce()

    suspend fun getProjectById(projectId: Long): WorkspaceProjectEntity? =
        projectDao.getProjectById(projectId)

    suspend fun getFilesOnce(projectId: Long): List<WorkspaceFileEntity> =
        fileDao.getFilesForProjectOnce(projectId)

    suspend fun getFileByPath(projectId: Long, relativePath: String): WorkspaceFileEntity? {
        val clean = ZeroTrustGuard.sanitizeRelativePath(relativePath) ?: return null
        return fileDao.getFileByPath(projectId, clean)
    }

    suspend fun logAudit(
        category: String,
        actor: String,
        target: String,
        verdict: String,
        details: String
    ) {
        auditDao.insertLog(
            SecurityAuditEntity(
                category = category,
                actor = actor,
                target = target,
                verdict = verdict,
                details = details
            )
        )
    }

    suspend fun clearAuditLogs() = auditDao.clearLogs()

    suspend fun saveFile(
        projectId: Long,
        relativePath: String,
        content: String,
        actor: String = "IDE_EDITOR"
    ): WorkspaceFileEntity {
        val cleanPath = ZeroTrustGuard.sanitizeRelativePath(relativePath)
            ?: throw SecurityException("Unsafe relative file path rejected: $relativePath")
        val hash = sandbox.writeFileToSandbox(projectId, cleanPath, content)
        val existing = fileDao.getFileByPath(projectId, cleanPath)
        val now = System.currentTimeMillis()
        val entity = WorkspaceFileEntity(
            id = existing?.id ?: 0,
            projectId = projectId,
            relativePath = cleanPath,
            language = FileSandboxManager.detectLanguage(cleanPath),
            content = content,
            sha256 = hash,
            updatedAt = now
        )
        val newId = fileDao.upsertFile(entity)
        projectDao.touchProject(projectId, now)
        if (actor != "SEED") {
            logAudit(
                category = "SANDBOX",
                actor = actor,
                target = cleanPath,
                verdict = "ALLOW",
                details = "Saved (${content.length} chars, SHA-256 ${hash.take(12)})"
            )
        }
        return entity.copy(id = if (entity.id == 0L) newId else entity.id)
    }

    suspend fun deleteFile(projectId: Long, relativePath: String, actor: String = "IDE_EDITOR") {
        val cleanPath = ZeroTrustGuard.sanitizeRelativePath(relativePath) ?: return
        sandbox.deleteFileFromSandbox(projectId, cleanPath)
        fileDao.deleteFileByPath(projectId, cleanPath)
        projectDao.touchProject(projectId)
        logAudit("SANDBOX", actor, cleanPath, "INFO", "Deleted file from local workspace sandbox")
    }

    suspend fun createProject(
        name: String,
        description: String,
        templateType: String
    ): Long {
        val cleanName = name.trim().ifBlank { "Sovereign Project" }.take(48)
        val cleanDesc = description.trim().ifBlank { "Local zero-trust workspace" }.take(160)
        val projectId = projectDao.insertProject(
            WorkspaceProjectEntity(
                name = cleanName,
                description = cleanDesc,
                templateType = templateType
            )
        )
        val starterFiles = buildTemplateFiles(cleanName, templateType)
        starterFiles.forEach { (path, content) ->
            saveFile(projectId, path, content, actor = "SEED")
        }
        createSnapshot(projectId, "Initial sovereign scaffold ($templateType)", actor = "SYSTEM")
        logAudit("SANDBOX", "IDE_USER", cleanName, "ALLOW", "Created local project ($templateType)")
        return projectId
    }

    suspend fun deleteProject(projectId: Long) {
        val project = projectDao.getProjectById(projectId) ?: return
        sandbox.deleteProjectSandbox(projectId)
        projectDao.deleteProjectById(projectId)
        logAudit("SANDBOX", "IDE_USER", project.name, "INFO", "Purged project and local sandbox files")
    }

    suspend fun createSnapshot(
        projectId: Long,
        message: String,
        actor: String = "IDE_USER"
    ): WorkspaceSnapshotEntity {
        val files = fileDao.getFilesForProjectOnce(projectId)
        val arr = JSONArray()
        val combinedHashInput = StringBuilder()
        files.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("path", f.relativePath)
                    put("content", f.content)
                    put("sha256", f.sha256)
                }
            )
            combinedHashInput.append(f.relativePath).append(':').append(f.sha256).append('\n')
        }
        val commitHash = FileSandboxManager.sha256Hex(combinedHashInput.toString() + System.currentTimeMillis()).take(16)
        val snapshot = WorkspaceSnapshotEntity(
            projectId = projectId,
            message = message.trim().ifBlank { "Local snapshot" },
            commitHash = commitHash,
            fileCount = files.size,
            filesJson = arr.toString()
        )
        val id = snapshotDao.insertSnapshot(snapshot)
        logAudit(
            category = "SNAPSHOT",
            actor = actor,
            target = "commit:$commitHash",
            verdict = "ALLOW",
            details = "${snapshot.message} (${files.size} files)"
        )
        return snapshot.copy(id = id)
    }

    suspend fun restoreSnapshot(snapshotId: Long): Int {
        val snap = snapshotDao.getSnapshotById(snapshotId) ?: return 0
        val arr = JSONArray(snap.filesJson)
        val currentFiles = fileDao.getFilesForProjectOnce(snap.projectId)
        currentFiles.forEach { sandbox.deleteFileFromSandbox(snap.projectId, it.relativePath) }
        fileDao.deleteAllFilesForProject(snap.projectId)
        var restored = 0
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val path = obj.getString("path")
            val content = obj.getString("content")
            saveFile(snap.projectId, path, content, actor = "SNAPSHOT_RESTORE")
            restored++
        }
        logAudit(
            category = "SNAPSHOT",
            actor = "IDE_USER",
            target = "restore:${snap.commitHash}",
            verdict = "ALLOW",
            details = "Restored $restored files from snapshot '${snap.message}'"
        )
        return restored
    }

    suspend fun recordAgentRun(run: AgentRunEntity): Long = agentRunDao.insertRun(run)

    suspend fun updateAgentRunStatus(runId: Long, status: String) =
        agentRunDao.updateStatus(runId, status)

    suspend fun getAgentRunById(runId: Long): AgentRunEntity? = agentRunDao.getRunById(runId)

    /**
     * Seeds default sovereign workspaces on first launch so the IDE is immediately productive.
     */
    suspend fun ensureStarterWorkspaces() {
        if (projectDao.getAllProjectsOnce().isNotEmpty()) return
        createProject(
            name = "Sovereign Pulse Web",
            description = "Zero-trust offline HTML5/JS tactical telemetry dashboard with live WebView & Web IDE preview.",
            templateType = "WEB_APP"
        )
        createProject(
            name = "Galaxy DeX Kotlin Core",
            description = "Local-first Kotlin cryptographic vault & autonomous worker module for Samsung devices.",
            templateType = "KOTLIN_ANDROID"
        )
        logAudit(
            category = "SANDBOX",
            actor = "AEGIS_BOOT",
            target = "sovereign_vault",
            verdict = "ALLOW",
            details = "Initialized 100% local Room & sandboxed workspace engine with Air-Gap ON."
        )
    }

    private fun buildTemplateFiles(projectName: String, templateType: String): Map<String, String> {
        return when (templateType) {
            "WEB_APP" -> mapOf(
                "index.html" to """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <meta http-equiv="Content-Security-Policy" content="default-src 'self' 'unsafe-inline'; connect-src 'none';" />
  <title>$projectName</title>
  <link rel="stylesheet" href="styles.css" />
</head>
<body>
  <main class="shell">
    <header class="hero">
      <span class="badge">ZERO-TRUST LOCAL RUNTIME</span>
      <h1>$projectName</h1>
      <p>100% air-gapped sovereign web module running locally on your Samsung device.</p>
    </header>
    <section class="grid">
      <article class="card">
        <h3>Local Cipher Hash</h3>
        <input id="seedInput" type="text" value="sovereign-galaxy-node" placeholder="Enter payload..." />
        <button id="hashBtn">Compute SHA-256</button>
        <code id="hashOutput">Ready...</code>
      </article>
      <article class="card">
        <h3>Telemetry Counter</h3>
        <div class="metric" id="counterValue">0</div>
        <button id="pulseBtn">Emit Local Pulse</button>
      </article>
    </section>
  </main>
  <script src="app.js"></script>
</body>
</html>
                """.trimIndent(),
                "styles.css" to """
:root {
  --bg: #07090d;
  --surface: #0e141e;
  --border: #213044;
  --emerald: #10e89a;
  --cyan: #38bdf8;
  --ink: #ebf2fa;
  --muted: #8ea3ba;
}
* { box-sizing: border-box; }
body {
  margin: 0;
  padding: 20px;
  background: radial-gradient(circle at top right, #0a2420 0%, var(--bg) 55%);
  color: var(--ink);
  font-family: system-ui, -apple-system, sans-serif;
}
.shell { max-width: 720px; margin: 0 auto; }
.badge {
  display: inline-block;
  padding: 4px 10px;
  border-radius: 999px;
  background: rgba(16, 232, 154, 0.14);
  border: 1px solid rgba(16, 232, 154, 0.4);
  color: var(--emerald);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.08em;
}
.hero h1 { margin: 12px 0 6px; font-size: 26px; }
.hero p { margin: 0 0 20px; color: var(--muted); }
.grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 14px; }
.card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 14px;
  padding: 16px;
}
input {
  width: 100%;
  padding: 10px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: #080c12;
  color: var(--ink);
  margin-bottom: 10px;
}
button {
  width: 100%;
  padding: 10px 14px;
  border-radius: 8px;
  border: none;
  background: var(--emerald);
  color: #032216;
  font-weight: 700;
  cursor: pointer;
}
code {
  display: block;
  margin-top: 12px;
  padding: 10px;
  border-radius: 8px;
  background: #080c12;
  color: var(--cyan);
  word-break: break-all;
  font-size: 12px;
}
.metric { font-size: 40px; font-weight: 800; color: var(--emerald); margin: 8px 0 12px; }
                """.trimIndent(),
                "app.js" to """
// Sovereign local script — zero external network requests.
let pulseCount = 0;

async function sha256Hex(input) {
  if (window.crypto && window.crypto.subtle) {
    const data = new TextEncoder().encode(input);
    const digest = await crypto.subtle.digest("SHA-256", data);
    return Array.from(new Uint8Array(digest))
      .map((b) => b.toString(16).padStart(2, "0"))
      .join("");
  }
  // Pure JS fallback when running in non-secure context
  let h = 0x811c9dc5;
  for (let i = 0; i < input.length; i++) {
    h ^= input.charCodeAt(i);
    h = Math.imul(h, 0x01000193);
  }
  return ("00000000" + (h >>> 0).toString(16)).slice(-8);
}

document.getElementById("hashBtn")?.addEventListener("click", async () => {
  const value = document.getElementById("seedInput").value || "";
  const hash = await sha256Hex(value);
  document.getElementById("hashOutput").textContent = hash;
  console.log("[Aegis] Local digest computed:", hash.slice(0, 16));
});

document.getElementById("pulseBtn")?.addEventListener("click", () => {
  pulseCount += 1;
  document.getElementById("counterValue").textContent = String(pulseCount);
  console.log("[Aegis] Pulse emitted:", pulseCount);
});
                """.trimIndent(),
                "README.md" to """
# $projectName

Sovereign zero-trust local web project managed inside **Aegis IDE**.

- Tap **Run / Preview** to execute inside the air-gapped WebView sandbox.
- Open the **Web IDE** tab to edit this project from Samsung DeX or a LAN browser.
- Open the **Agent** tab to run autonomous local audits, refactors, or feature synthesis.
                """.trimIndent()
            )

            "KOTLIN_ANDROID" -> mapOf(
                "src/SovereignVault.kt" to """
package sovereign.core

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Zero-trust local credential & artifact digest vault.
 * Operates completely offline with zero third-party telemetry.
 */
class SovereignVault {
    private val rng = SecureRandom()
    private val entries = linkedMapOf<String, String>()

    fun issueEphemeralToken(bytes: Int = 32): String {
        val buf = ByteArray(bytes)
        rng.nextBytes(buf)
        return buf.joinToString("") { "%02x".format(it) }
    }

    fun sealRecord(key: String, payload: String): String {
        require(key.isNotBlank()) { "Record key must not be blank" }
        val digest = sha256(payload)
        entries[key] = digest
        return digest
    }

    fun verifyRecord(key: String, payload: String): Boolean {
        val stored = entries[key] ?: return false
        val actual = sha256(payload)
        return MessageDigest.isEqual(stored.toByteArray(), actual.toByteArray())
    }

    private fun sha256(input: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return hash.joinToString("") { "%02x".format(it) }
    }
}
                """.trimIndent(),
                "src/DexWorkspaceConfig.json" to """
{
  "project": "$projectName",
  "sovereignty": {
    "airGapDefault": true,
    "telemetry": "disabled",
    "thirdPartySdks": [],
    "targetDevice": "Samsung Galaxy & DeX"
  }
}
                """.trimIndent(),
                "README.md" to """
# $projectName

Local-first Kotlin module for Samsung Galaxy & DeX workflows.
Use the **Agent** tab to generate unit tests, audit cryptographic routines, or extend modules.
                """.trimIndent()
            )

            "PYTHON_AGENT" -> mapOf(
                "main.py" to """
\"\"\"$projectName — Sovereign Local Python Automation Script.\"\"\"
import hashlib
import json
from pathlib import Path


def compute_manifest(root: Path) -> dict:
    manifest = {}
    for file_path in sorted(root.rglob("*")):
        if file_path.is_file():
            digest = hashlib.sha256(file_path.read_bytes()).hexdigest()
            manifest[str(file_path.relative_to(root))] = digest
    return manifest


if __name__ == "__main__":
    result = compute_manifest(Path("."))
    print(json.dumps({"sovereign_files": len(result), "hashes": result}, indent=2))
                """.trimIndent(),
                "policy.json" to """
{
  "name": "$projectName",
  "egress": "deny_all",
  "runtime": "local_python"
}
                """.trimIndent()
            )

            else -> mapOf(
                "notes.md" to "# $projectName\n\nSovereign blank workspace ready for local autonomous coding.\n"
            )
        }
    }
}
