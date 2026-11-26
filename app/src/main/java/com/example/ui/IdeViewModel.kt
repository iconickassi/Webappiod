package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.FileSandboxManager
import com.example.data.local.SecurityAuditEntity
import com.example.data.local.SovereignIdeDatabase
import com.example.data.local.WorkspaceFileEntity
import com.example.data.local.WorkspaceProjectEntity
import com.example.data.local.WorkspaceSnapshotEntity
import com.example.data.preferences.LlmProviderType
import com.example.data.preferences.SovereignPreferencesRepository
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.ai.AgentPatch
import com.example.engine.ai.AutonomousAgentEngine
import com.example.engine.ai.LocalLlmClient
import com.example.engine.ai.ModelDiscoveryResult
import com.example.engine.ai.ParsedAgentRun
import com.example.engine.ide.CodeDiagnostic
import com.example.engine.ide.CodeDiagnosticsEngine
import com.example.engine.ide.SovereignTerminalEngine
import com.example.engine.ide.TerminalEntry
import com.example.engine.security.ZeroTrustGuard
import com.example.engine.web.EmbeddedWebIdeServer
import com.example.engine.web.WebServerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class IdeDestination(val route: String, val label: String) {
    WORKSPACE("workspace", "Workspace"),
    AGENT("agent", "Agent"),
    WEB_BRIDGE("web_bridge", "Web IDE"),
    ZERO_TRUST("zero_trust", "Zero Trust")
}

enum class BottomPaneTab { TERMINAL, DIAGNOSTICS, PREVIEW }

data class EditorBufferState(
    val activeFilePath: String? = null,
    val content: String = "",
    val language: String = "plaintext",
    val isDirty: Boolean = false,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList()
)

class IdeViewModel(application: Application) : AndroidViewModel(application) {

    private val db = SovereignIdeDatabase.getInstance(application)
    private val sandbox = FileSandboxManager(application)
    private val repository = SovereignIdeRepository(db, sandbox)
    private val prefsRepo = SovereignPreferencesRepository(application)
    private val llmClient = LocalLlmClient(repository)
    private val agentEngine = AutonomousAgentEngine(repository, llmClient)
    private val terminalEngine = SovereignTerminalEngine(repository)

    val settings: StateFlow<SovereignSettings> = prefsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SovereignSettings()
    )

    private val webServer = EmbeddedWebIdeServer(
        repository = repository,
        agentEngine = agentEngine,
        terminalEngine = terminalEngine,
        settingsProvider = { settings.value }
    )
    val webServerState: StateFlow<WebServerState> = webServer.state

    val projects: StateFlow<List<WorkspaceProjectEntity>> = repository.observeProjects().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _selectedProjectId = MutableStateFlow<Long?>(null)
    val selectedProjectId: StateFlow<Long?> = _selectedProjectId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val projectFiles: StateFlow<List<WorkspaceFileEntity>> = _selectedProjectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeFiles(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val snapshots: StateFlow<List<WorkspaceSnapshotEntity>> = _selectedProjectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeSnapshots(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val agentRuns: StateFlow<List<ParsedAgentRun>> = _selectedProjectId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList())
            else repository.observeAgentRuns(id).map { list -> list.map(AutonomousAgentEngine::parseRun) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<SecurityAuditEntity>> = repository.observeAuditLogs().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _editorBuffer = MutableStateFlow(EditorBufferState())
    val editorBuffer: StateFlow<EditorBufferState> = _editorBuffer.asStateFlow()

    private val _diagnostics = MutableStateFlow<List<CodeDiagnostic>>(emptyList())
    val diagnostics: StateFlow<List<CodeDiagnostic>> = _diagnostics.asStateFlow()

    private val _terminalLogs = MutableStateFlow(
        listOf(
            TerminalEntry(
                command = "boot",
                output = "Aegis Sovereign Sandbox Shell initialized. Air-Gap Zero-Trust active.\nType 'help' for workspace commands."
            )
        )
    )
    val terminalLogs: StateFlow<List<TerminalEntry>> = _terminalLogs.asStateFlow()

    private val _previewHtml = MutableStateFlow("")
    val previewHtml: StateFlow<String> = _previewHtml.asStateFlow()

    private val _previewConsole = MutableStateFlow<List<String>>(emptyList())
    val previewConsole: StateFlow<List<String>> = _previewConsole.asStateFlow()

    private val _isAgentRunning = MutableStateFlow(false)
    val isAgentRunning: StateFlow<Boolean> = _isAgentRunning.asStateFlow()

    private val _discoveredModels = MutableStateFlow<List<String>>(emptyList())
    val discoveredModels: StateFlow<List<String>> = _discoveredModels.asStateFlow()

    private val _discoveryStatus = MutableStateFlow<String?>(null)
    val discoveryStatus: StateFlow<String?> = _discoveryStatus.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureStarterWorkspaces()
            val all = repository.getProjectsOnce()
            if (all.isNotEmpty() && _selectedProjectId.value == null) {
                selectProject(all.first().id)
            }
        }

        // Keep diagnostics and active file synced when files update from Web IDE or Agent
        viewModelScope.launch {
            projectFiles.collect { files ->
                val currentPath = _editorBuffer.value.activeFilePath
                if (files.isEmpty()) {
                    _editorBuffer.value = EditorBufferState()
                    _diagnostics.value = emptyList()
                    return@collect
                }
                val match = files.find { it.relativePath == currentPath }
                if (match == null) {
                    val first = files.first()
                    openFileInternal(first)
                } else if (!_editorBuffer.value.isDirty && match.content != _editorBuffer.value.content) {
                    openFileInternal(match)
                }
                refreshDiagnostics(files)
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun selectProject(projectId: Long) {
        if (_selectedProjectId.value == projectId) return
        _selectedProjectId.value = projectId
        _editorBuffer.value = EditorBufferState()
        viewModelScope.launch {
            val files = repository.getFilesOnce(projectId)
            files.firstOrNull()?.let { openFileInternal(it) }
            refreshDiagnostics(files)
            rebuildPreviewBundle(files)
        }
    }

    fun openFile(file: WorkspaceFileEntity) {
        openFileInternal(file)
    }

    private fun openFileInternal(file: WorkspaceFileEntity) {
        _editorBuffer.value = EditorBufferState(
            activeFilePath = file.relativePath,
            content = file.content,
            language = file.language,
            isDirty = false,
            undoStack = emptyList(),
            redoStack = emptyList()
        )
    }

    fun updateEditorContent(newContent: String) {
        val current = _editorBuffer.value
        if (current.content == newContent) return
        val nextUndo = (current.undoStack + current.content).takeLast(30)
        _editorBuffer.value = current.copy(
            content = newContent,
            isDirty = true,
            undoStack = nextUndo,
            redoStack = emptyList()
        )
        val path = current.activeFilePath ?: return
        val singleDiags = CodeDiagnosticsEngine.analyzeFile(path, current.language, newContent)
        val otherDiags = _diagnostics.value.filter { it.filePath != path }
        _diagnostics.value = singleDiags + otherDiags
    }

    fun insertEditorSnippet(snippet: String) {
        val current = _editorBuffer.value
        updateEditorContent(current.content + snippet)
    }

    fun undoEditor() {
        val current = _editorBuffer.value
        val prev = current.undoStack.lastOrNull() ?: return
        _editorBuffer.value = current.copy(
            content = prev,
            isDirty = true,
            undoStack = current.undoStack.dropLast(1),
            redoStack = (current.redoStack + current.content).takeLast(30)
        )
    }

    fun redoEditor() {
        val current = _editorBuffer.value
        val next = current.redoStack.lastOrNull() ?: return
        _editorBuffer.value = current.copy(
            content = next,
            isDirty = true,
            undoStack = (current.undoStack + current.content).takeLast(30),
            redoStack = current.redoStack.dropLast(1)
        )
    }

    fun saveActiveFile() {
        val projectId = _selectedProjectId.value ?: return
        val buf = _editorBuffer.value
        val path = buf.activeFilePath ?: return
        viewModelScope.launch {
            repository.saveFile(projectId, path, buf.content, actor = "IDE_EDITOR")
            _editorBuffer.update { it.copy(isDirty = false) }
            rebuildPreviewBundle(repository.getFilesOnce(projectId))
            showMessage("Saved $path locally")
        }
    }

    fun formatActiveFile() {
        val buf = _editorBuffer.value
        if (buf.activeFilePath == null) return
        val formatted = CodeDiagnosticsEngine.formatCode(buf.language, buf.content)
        updateEditorContent(formatted)
        saveActiveFile()
    }

    fun createNewFile(rawPath: String) {
        val projectId = _selectedProjectId.value ?: return
        val clean = ZeroTrustGuard.sanitizeRelativePath(rawPath)
        if (clean == null) {
            showMessage("Invalid path. Avoid leading slashes or '..'")
            return
        }
        viewModelScope.launch {
            val saved = repository.saveFile(projectId, clean, "", actor = "IDE_USER")
            openFileInternal(saved)
            showMessage("Created $clean")
        }
    }

    fun deleteFile(relativePath: String) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            repository.deleteFile(projectId, relativePath, actor = "IDE_USER")
            if (_editorBuffer.value.activeFilePath == relativePath) {
                val remaining = repository.getFilesOnce(projectId)
                remaining.firstOrNull()?.let { openFileInternal(it) } ?: run {
                    _editorBuffer.value = EditorBufferState()
                }
            }
            showMessage("Deleted $relativePath")
        }
    }

    fun createProject(name: String, description: String, templateType: String) {
        viewModelScope.launch {
            val id = repository.createProject(name, description, templateType)
            selectProject(id)
            showMessage("Created sovereign workspace '$name'")
        }
    }

    fun deleteCurrentProject() {
        val id = _selectedProjectId.value ?: return
        viewModelScope.launch {
            repository.deleteProject(id)
            val remaining = repository.getProjectsOnce()
            if (remaining.isNotEmpty()) {
                selectProject(remaining.first().id)
            } else {
                _selectedProjectId.value = null
                _editorBuffer.value = EditorBufferState()
            }
            showMessage("Workspace purged from local vault")
        }
    }

    fun refreshPreview() {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            if (_editorBuffer.value.isDirty && _editorBuffer.value.activeFilePath != null) {
                repository.saveFile(
                    projectId,
                    _editorBuffer.value.activeFilePath!!,
                    _editorBuffer.value.content,
                    actor = "IDE_PREVIEW"
                )
                _editorBuffer.update { it.copy(isDirty = false) }
            }
            _previewConsole.value = emptyList()
            rebuildPreviewBundle(repository.getFilesOnce(projectId))
        }
    }

    fun appendPreviewConsole(line: String) {
        _previewConsole.update { (it + line).takeLast(40) }
    }

    private fun rebuildPreviewBundle(files: List<WorkspaceFileEntity>) {
        val map = files.associate { it.relativePath to it.content }
        _previewHtml.value = EmbeddedWebIdeServer.bundleHtmlPreview(map)
    }

    private fun refreshDiagnostics(files: List<WorkspaceFileEntity>) {
        _diagnostics.value = files.flatMap {
            CodeDiagnosticsEngine.analyzeFile(it.relativePath, it.language, it.content)
        }
    }

    // --- Terminal ---
    fun runTerminalCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.equals("clear", ignoreCase = true)) {
            _terminalLogs.value = emptyList()
            return
        }
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val activeUrl = if (webServerState.value.isRunning) {
                webServerState.value.lanUrl ?: webServerState.value.loopbackUrl
            } else null
            val entry = terminalEngine.execute(trimmed, projectId, settings.value, activeUrl)
            _terminalLogs.update { (it + entry).takeLast(60) }
        }
    }

    // --- Autonomous Agent ---
    fun runAutonomousAgent(prompt: String) {
        val projectId = _selectedProjectId.value ?: return
        if (prompt.isBlank() || _isAgentRunning.value) return
        viewModelScope.launch {
            _isAgentRunning.value = true
            try {
                if (_editorBuffer.value.isDirty && _editorBuffer.value.activeFilePath != null) {
                    repository.saveFile(
                        projectId,
                        _editorBuffer.value.activeFilePath!!,
                        _editorBuffer.value.content,
                        actor = "IDE_AUTOSAVE"
                    )
                    _editorBuffer.update { it.copy(isDirty = false) }
                }
                val result = agentEngine.executeTask(
                    projectId = projectId,
                    prompt = prompt,
                    activeFilePath = _editorBuffer.value.activeFilePath,
                    settings = settings.value
                )
                if (result.entity.status == "APPLIED") {
                    rebuildPreviewBundle(repository.getFilesOnce(projectId))
                    showMessage("Agent synthesized & auto-applied ${result.patches.size} patch(es)")
                } else {
                    showMessage("Agent planned ${result.patches.size} patch(es) for review")
                }
            } finally {
                _isAgentRunning.value = false
            }
        }
    }

    fun applyAgentPatches(runId: Long, patches: List<AgentPatch>) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            agentEngine.applyPatches(projectId, runId, patches)
            val files = repository.getFilesOnce(projectId)
            patches.firstOrNull()?.let { p ->
                files.find { it.relativePath == p.relativePath }?.let { openFileInternal(it) }
            }
            rebuildPreviewBundle(files)
            showMessage("Applied ${patches.size} patch(es) with auto-rollback snapshot")
        }
    }

    fun revertAgentPatches(runId: Long, patches: List<AgentPatch>) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            agentEngine.revertPatches(projectId, runId, patches)
            rebuildPreviewBundle(repository.getFilesOnce(projectId))
            showMessage("Reverted agent patches")
        }
    }

    // --- Snapshots & SAF Backup ---
    fun commitSnapshot(message: String) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val snap = repository.createSnapshot(projectId, message, actor = "IDE_USER")
            showMessage("Snapshot ${snap.commitHash} sealed (${snap.fileCount} files)")
        }
    }

    fun restoreSnapshot(snapshotId: Long) {
        viewModelScope.launch {
            val count = repository.restoreSnapshot(snapshotId)
            val pid = _selectedProjectId.value
            if (pid != null) {
                val files = repository.getFilesOnce(pid)
                files.firstOrNull()?.let { openFileInternal(it) }
                rebuildPreviewBundle(files)
            }
            showMessage("Restored $count files from local snapshot")
        }
    }

    fun importFileFromUri(uri: Uri) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    var name = "imported_file.txt"
                    resolver.query(uri, null, null, null, null)?.use { cursor ->
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && cursor.moveToFirst()) {
                            name = cursor.getString(idx) ?: name
                        }
                    }
                    val safeName = ZeroTrustGuard.sanitizeRelativePath(name) ?: "imported_${System.currentTimeMillis()}.txt"
                    val content = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    safeName to content
                }
            }
            result.onSuccess { (safeName, content) ->
                val saved = repository.saveFile(projectId, safeName, content, actor = "SAF_IMPORT")
                openFileInternal(saved)
                showMessage("Imported $safeName into local sandbox")
            }.onFailure {
                showMessage("Import failed: ${it.message}")
            }
        }
    }

    fun exportProjectZipToUri(uri: Uri) {
        val projectId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val project = repository.getProjectById(projectId) ?: return@launch
            val files = repository.getFilesOnce(projectId)
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                        ?: error("Cannot open output stream")
                    out.use { sandbox.exportProjectToZip(project.name, files, it) }
                }
            }
            outcome.onSuccess {
                repository.logAudit("SANDBOX", "IDE_USER", project.name, "ALLOW", "Exported ${files.size} files as ZIP archive")
                showMessage("Exported '${project.name}' (${files.size} files) to ZIP")
            }.onFailure {
                showMessage("Export failed: ${it.message}")
            }
        }
    }

    // --- Embedded Web IDE Server ---
    fun toggleWebServer(port: Int, bindLan: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateWebServerConfig(port, bindLan)
            if (webServerState.value.isRunning) {
                webServer.stop()
                showMessage("Embedded Web IDE server stopped")
            } else {
                webServer.start(port, bindLan)
                if (webServerState.value.isRunning) {
                    showMessage("Web IDE live on port $port")
                }
            }
        }
    }

    fun restartWebServerWithConfig(port: Int, bindLan: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateWebServerConfig(port, bindLan)
            if (webServerState.value.isRunning) {
                webServer.start(port, bindLan)
                showMessage("Web IDE rebound to ${if (bindLan) "LAN 0.0.0.0" else "Loopback 127.0.0.1"}:$port")
            }
        }
    }

    fun rotateWebToken() {
        webServer.rotateToken()
        showMessage("256-bit Web IDE session token rotated")
    }

    fun activateKillSwitch() {
        webServer.emergencyKillSwitch()
        viewModelScope.launch {
            prefsRepo.updateAirGap(true)
            showMessage("KILL SWITCH: Web server terminated, token revoked, Air-Gap locked ON")
        }
    }

    // --- Zero-Trust & Local LLM Preferences ---
    fun setAirGapEnforced(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateAirGap(enabled)
            repository.logAudit(
                category = if (enabled) "EGRESS_BLOCK" else "EGRESS_ALLOW",
                actor = "IDE_USER",
                target = "master_air_gap",
                verdict = "INFO",
                details = if (enabled) "Master Air-Gap LOCKED ON (Zero Outbound Egress)" else "Local Allowlist Bridge enabled"
            )
        }
    }

    fun setAllowLanLlm(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateAllowLanLlm(enabled)
        }
    }

    fun saveLlmConfig(
        provider: LlmProviderType,
        endpointUrl: String,
        modelName: String,
        bearerToken: String,
        hostAllowlist: String
    ) {
        viewModelScope.launch {
            prefsRepo.updateLlmConfig(provider, endpointUrl, modelName, bearerToken, hostAllowlist)
            showMessage("Saved sovereign LLM runtime policy")
        }
    }

    fun updateEditorPreferences(fontSizeSp: Int, wordWrap: Boolean, autoApply: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateEditorPrefs(fontSizeSp, wordWrap, autoApply)
        }
    }

    fun discoverLocalModels() {
        viewModelScope.launch {
            _discoveryStatus.value = "Probing local runtime through Zero-Trust Firewall..."
            when (val res = llmClient.discoverModels(settings.value)) {
                is ModelDiscoveryResult.Success -> {
                    _discoveredModels.value = res.models
                    _discoveryStatus.value = if (res.models.isEmpty()) {
                        "Connected, but no models reported."
                    } else {
                        "Discovered ${res.models.size} local model(s)."
                    }
                }
                is ModelDiscoveryResult.BlockedByZeroTrust -> {
                    _discoveryStatus.value = "ZERO-TRUST BLOCK: ${res.reason}"
                }
                is ModelDiscoveryResult.Error -> {
                    _discoveryStatus.value = res.message
                }
            }
        }
    }

    fun clearAuditLogs() {
        viewModelScope.launch {
            repository.clearAuditLogs()
            showMessage("Cleared local audit ledger")
        }
    }

    override fun onCleared() {
        super.onCleared()
        webServer.stop("App process cleared")
    }
}
