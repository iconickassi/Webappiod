package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.IdeDestination
import com.example.ui.IdeViewModel
import com.example.ui.screens.AgentScreen
import com.example.ui.screens.WebBridgeScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.screens.ZeroTrustScreen
import com.example.ui.theme.AegisIdeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            AegisIdeTheme(darkTheme = true) {
                AegisIdeApp()
            }
        }
    }
}

@Composable
fun AegisIdeApp(viewModel: IdeViewModel = viewModel()) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val selectedProjectId by viewModel.selectedProjectId.collectAsStateWithLifecycle()
    val files by viewModel.projectFiles.collectAsStateWithLifecycle()
    val snapshots by viewModel.snapshots.collectAsStateWithLifecycle()
    val agentRuns by viewModel.agentRuns.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val webState by viewModel.webServerState.collectAsStateWithLifecycle()
    val editorBuffer by viewModel.editorBuffer.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val terminalLogs by viewModel.terminalLogs.collectAsStateWithLifecycle()
    val previewHtml by viewModel.previewHtml.collectAsStateWithLifecycle()
    val previewConsole by viewModel.previewConsole.collectAsStateWithLifecycle()
    val isAgentRunning by viewModel.isAgentRunning.collectAsStateWithLifecycle()
    val discoveredModels by viewModel.discoveredModels.collectAsStateWithLifecycle()
    val discoveryStatus by viewModel.discoveryStatus.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentDestination by rememberSaveable { mutableStateOf(IdeDestination.WORKSPACE) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    // Back button returns to Workspace from secondary destinations before exiting
    BackHandler(enabled = currentDestination != IdeDestination.WORKSPACE) {
        currentDestination = IdeDestination.WORKSPACE
    }

    // Zero-permission Android Storage Access Framework (SAF) launchers
    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importFileFromUri(it) }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let { viewModel.exportProjectZipToUri(it) }
    }

    val activeProjectName = projects.find { it.id == selectedProjectId }?.name ?: "Workspace"

    val navItems = listOf(
        Triple(IdeDestination.WORKSPACE, Icons.Filled.Code, Icons.Outlined.Code),
        Triple(IdeDestination.AGENT, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
        Triple(IdeDestination.WEB_BRIDGE, Icons.Filled.Public, Icons.Outlined.Public),
        Triple(IdeDestination.ZERO_TRUST, Icons.Filled.Security, Icons.Outlined.Security)
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 820.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { (dest, filledIcon, outlinedIcon) ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) filledIcon else outlinedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { (dest, filledIcon, outlinedIcon) ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) filledIcon else outlinedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentDestination) {
                        IdeDestination.WORKSPACE -> WorkspaceScreen(
                            projects = projects,
                            selectedProjectId = selectedProjectId,
                            files = files,
                            buffer = editorBuffer,
                            diagnostics = diagnostics,
                            terminalLogs = terminalLogs,
                            previewHtml = previewHtml,
                            previewConsole = previewConsole,
                            settings = settings,
                            webServerLive = webState.isRunning,
                            onSelectProject = viewModel::selectProject,
                            onCreateProject = viewModel::createProject,
                            onOpenFile = viewModel::openFile,
                            onCreateFile = viewModel::createNewFile,
                            onDeleteFile = viewModel::deleteFile,
                            onContentChange = viewModel::updateEditorContent,
                            onInsertSnippet = viewModel::insertEditorSnippet,
                            onUndo = viewModel::undoEditor,
                            onRedo = viewModel::redoEditor,
                            onSave = viewModel::saveActiveFile,
                            onFormat = viewModel::formatActiveFile,
                            onCommitSnapshot = viewModel::commitSnapshot,
                            onRunTerminalCommand = viewModel::runTerminalCommand,
                            onRefreshPreview = viewModel::refreshPreview,
                            onPreviewConsoleLog = viewModel::appendPreviewConsole
                        )

                        IdeDestination.AGENT -> AgentScreen(
                            projectName = activeProjectName,
                            activeFilePath = editorBuffer.activeFilePath,
                            settings = settings,
                            runs = agentRuns,
                            isRunning = isAgentRunning,
                            onRunTask = viewModel::runAutonomousAgent,
                            onApplyPatches = viewModel::applyAgentPatches,
                            onRevertPatches = viewModel::revertAgentPatches,
                            onToggleAutoApply = { auto ->
                                viewModel.updateEditorPreferences(
                                    settings.editorFontSizeSp,
                                    settings.wordWrap,
                                    auto
                                )
                            }
                        )

                        IdeDestination.WEB_BRIDGE -> WebBridgeScreen(
                            webState = webState,
                            settings = settings,
                            onToggleServer = viewModel::toggleWebServer,
                            onRebindServer = viewModel::restartWebServerWithConfig,
                            onRotateToken = viewModel::rotateWebToken,
                            onActivateKillSwitch = viewModel::activateKillSwitch,
                            onNotify = viewModel::showMessage
                        )

                        IdeDestination.ZERO_TRUST -> ZeroTrustScreen(
                            settings = settings,
                            snapshots = snapshots,
                            auditLogs = auditLogs,
                            discoveredModels = discoveredModels,
                            discoveryStatus = discoveryStatus,
                            onSetAirGap = viewModel::setAirGapEnforced,
                            onSetAllowLanLlm = viewModel::setAllowLanLlm,
                            onSaveLlmConfig = viewModel::saveLlmConfig,
                            onDiscoverModels = viewModel::discoverLocalModels,
                            onUpdateEditorPrefs = viewModel::updateEditorPreferences,
                            onRestoreSnapshot = viewModel::restoreSnapshot,
                            onImportFile = { importFileLauncher.launch(arrayOf("*/*")) },
                            onExportZip = {
                                val slug = activeProjectName.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                                exportZipLauncher.launch("${slug}_sovereign.zip")
                            },
                            onClearAuditLogs = viewModel::clearAuditLogs
                        )
                    }
                }
            }
        }
    }
}
