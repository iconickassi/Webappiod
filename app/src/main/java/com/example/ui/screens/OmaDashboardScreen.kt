package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AgentCommandLogEntity
import com.example.data.local.AgentStatusLogEntity
import com.example.data.local.AutonomousOpsRunEntity
import com.example.data.local.ConnectedPlatformEntity
import com.example.data.local.EnterpriseAccountEntity
import com.example.data.local.GitHubAccountEntity
import com.example.data.local.OmaMemoryEntity
import com.example.data.local.OmaNotificationEntity
import com.example.data.local.WorkforceAgentEntity
import com.example.data.local.WorkspaceProjectEntity
import com.example.data.local.WorkspaceTaskEntity
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.LedgerVerificationReport
import com.example.engine.ai.DetectedGgufModel
import com.example.engine.ai.ParsedOmaMessage
import com.example.engine.telemetry.NetworkEgressSnapshot
import com.example.engine.telemetry.SovereignNotificationManager
import com.example.engine.telemetry.SystemResourceSnapshot
import com.example.engine.web.WebServerState
import com.example.ui.components.AgentNetworkEgressMonitorCard
import com.example.ui.components.AgentStatusLogCard
import com.example.ui.components.CustomColorPresetsGrid
import com.example.ui.components.ExpandableCommandLogCard
import com.example.ui.components.NotificationCenterDialog
import com.example.ui.components.OmaMemoryEditorDialog
import com.example.ui.components.PerformanceActivityChartsCard
import com.example.ui.components.SovereignCard
import com.example.ui.components.StatusBeaconPill
import com.example.ui.components.SystemResourceMonitorCard
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.CustomColorPresetSlot
import com.example.ui.theme.DesignCustomization
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class OmaTab(val label: String, val icon: ImageVector) {
    OVERVIEW("Overview", Icons.Default.Dashboard),
    COMMAND("Command", Icons.Default.ChatBubbleOutline),
    MEMORY("Memory", Icons.Default.Psychology),
    CONTROLS("Controls", Icons.Default.Tune)
}

@Composable
fun OmaDashboardScreen(
    activeAccount: EnterpriseAccountEntity?,
    projects: List<WorkspaceProjectEntity>,
    activeProject: WorkspaceProjectEntity?,
    projectTasks: List<WorkspaceTaskEntity>,
    accountTasks: List<WorkspaceTaskEntity>,
    accountOpsRuns: List<AutonomousOpsRunEntity>,
    workforce: List<WorkforceAgentEntity>,
    gitAccounts: List<GitHubAccountEntity>,
    platforms: List<ConnectedPlatformEntity>,
    detectedGgufModels: List<DetectedGgufModel>,
    activeBridgeModel: DetectedGgufModel?,
    ledgerVerification: LedgerVerificationReport?,
    webState: WebServerState,
    settings: SovereignSettings,
    omaMemories: List<OmaMemoryEntity>,
    omaMessages: List<ParsedOmaMessage>,
    agentCommandLogs: List<AgentCommandLogEntity>,
    agentStatusLogs: List<AgentStatusLogEntity>,
    notifications: List<OmaNotificationEntity>,
    unreadNotificationCount: Int,
    isOmaBusy: Boolean,
    isPlatformSaving: Boolean,
    hasUnsavedChanges: Boolean,
    hasNotificationPermission: Boolean,
    systemResources: SystemResourceSnapshot,
    isResourceMonitorPaused: Boolean,
    activeAutonomousWorkers: Int,
    onToggleResourceMonitorPaused: () -> Unit,
    networkEgress: NetworkEgressSnapshot,
    onRefreshNetworkEgress: () -> Unit,
    onResetNetworkEgress: () -> Unit,
    onEngageAirGapFromEgress: () -> Unit,
    onUpdateEgressAlertThreshold: (Long) -> Unit,
    isAutoSetupRunning: Boolean,
    onRunAiAutoSetup: () -> Unit,
    onNotify: (String) -> Unit,
    onSendCommand: (String) -> Unit,
    onClearChat: () -> Unit,
    onSavePlatformWide: () -> Unit,
    onClearCommandLogs: () -> Unit,
    onClearStatusLogs: () -> Unit,
    onSaveMemory: (Long, String, String, String, Boolean) -> Unit,
    onToggleMemoryPinned: (Long, Boolean) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onUpdateOmaSettings: (Boolean, String, String, String, Boolean) -> Unit,
    onUpdateNotificationSettings: (Boolean, Boolean, Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSendTestNotification: () -> Unit,
    onSendTestAlert: (String) -> Unit,
    onMarkNotificationRead: (Long) -> Unit,
    onMarkAllNotificationsRead: () -> Unit,
    onDeleteNotification: (Long) -> Unit,
    onClearAllNotifications: () -> Unit,
    onSaveCustomPreset: (Int, String, DesignCustomization) -> Unit,
    onApplyCustomPreset: (CustomColorPresetSlot) -> Unit,
    onClearCustomPreset: (Int) -> Unit,
    onUpdateAutoSaveOnChange: (Boolean, Long) -> Unit,
    onNavigateToTarget: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(OmaTab.OVERVIEW) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<OmaMemoryEntity?>(null) }

    val personaName = settings.omaPersonaName.ifBlank { "OMa" }

    Box(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 980.dp)) {
            // Minimalist Executive Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (settings.omaEnabled) MaterialTheme.colorScheme.primary else AmberSignal)
                        )
                        Text(
                            text = personaName,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        StatusBeaconPill(
                            label = settings.omaAutonomyMode.replace('_', ' '),
                            accentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                    val saveTimeText = remember(settings.lastPlatformSaveAtMs) {
                        if (settings.lastPlatformSaveAtMs > 0L) {
                            " · Saved ${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(settings.lastPlatformSaveAtMs))}"
                        } else ""
                    }
                    Text(
                        text = "${activeAccount?.orgName ?: "Sovereign"} · ${activeProject?.name ?: "No workspace"}$saveTimeText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        onClick = onSavePlatformWide,
                        enabled = !isPlatformSaving,
                        shape = RoundedCornerShape(999.dp),
                        color = if (hasUnsavedChanges) AmberSignal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            0.75.dp,
                            if (hasUnsavedChanges) AmberSignal else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.testTag("oma_save_all_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isPlatformSaving) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Save,
                                    contentDescription = "Save entire platform",
                                    tint = if (hasUnsavedChanges) AmberSignal else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = if (isPlatformSaving) "Saving…" else if (hasUnsavedChanges) "Save*" else "Save All",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    IconButton(
                        onClick = { showNotificationsDialog = true },
                        modifier = Modifier.size(48.dp).testTag("oma_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationCount > 0) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ) {
                                        Text(if (unreadNotificationCount > 9) "9+" else "$unreadNotificationCount")
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (unreadNotificationCount > 0) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                                contentDescription = "Open notifications",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Clean Minimalist Segmented Navigation Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OmaTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Surface(
                        onClick = { activeTab = tab },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            0.75.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.testTag("oma_tab_${tab.name.lowercase(Locale.US)}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (activeTab) {
                    OmaTab.OVERVIEW -> OmaOverviewPane(
                        personaName = personaName,
                        projects = projects,
                        activeProject = activeProject,
                        projectTasks = projectTasks,
                        accountTasks = accountTasks,
                        accountOpsRuns = accountOpsRuns,
                        workforce = workforce,
                        gitAccounts = gitAccounts,
                        platforms = platforms,
                        detectedGgufModels = detectedGgufModels,
                        activeBridgeModel = activeBridgeModel,
                        ledgerVerification = ledgerVerification,
                        webState = webState,
                        settings = settings,
                        omaMemories = omaMemories,
                        agentCommandLogs = agentCommandLogs,
                        agentStatusLogs = agentStatusLogs,
                        isOmaBusy = isOmaBusy,
                        isPlatformSaving = isPlatformSaving,
                        systemResources = systemResources,
                        isResourceMonitorPaused = isResourceMonitorPaused,
                        activeAutonomousWorkers = activeAutonomousWorkers,
                        onToggleResourceMonitorPaused = onToggleResourceMonitorPaused,
                        networkEgress = networkEgress,
                        onRefreshNetworkEgress = onRefreshNetworkEgress,
                        onResetNetworkEgress = onResetNetworkEgress,
                        onEngageAirGapFromEgress = onEngageAirGapFromEgress,
                        onUpdateEgressAlertThreshold = onUpdateEgressAlertThreshold,
                        isAutoSetupRunning = isAutoSetupRunning,
                        onRunAiAutoSetup = onRunAiAutoSetup,
                        onNotify = onNotify,
                        onSavePlatformWide = onSavePlatformWide,
                        onClearCommandLogs = onClearCommandLogs,
                        onClearStatusLogs = onClearStatusLogs,
                        onQuickCommand = { cmd ->
                            onSendCommand(cmd)
                            activeTab = OmaTab.COMMAND
                        },
                        onOpenCommandTab = { activeTab = OmaTab.COMMAND },
                        onNavigateToTarget = onNavigateToTarget
                    )

                    OmaTab.COMMAND -> OmaCommandChatPane(
                        personaName = personaName,
                        messages = omaMessages,
                        isBusy = isOmaBusy,
                        autonomyMode = settings.omaAutonomyMode,
                        onSendCommand = onSendCommand,
                        onClearChat = onClearChat
                    )

                    OmaTab.MEMORY -> OmaMemoryVaultPane(
                        memories = omaMemories,
                        onAddClick = {
                            editingMemory = null
                            showMemoryDialog = true
                        },
                        onEditClick = { mem ->
                            editingMemory = mem
                            showMemoryDialog = true
                        },
                        onTogglePinned = onToggleMemoryPinned,
                        onDelete = onDeleteMemory
                    )

                    OmaTab.CONTROLS -> OmaControlsPane(
                        settings = settings,
                        hasNotificationPermission = hasNotificationPermission,
                        onUpdateOmaSettings = onUpdateOmaSettings,
                        onUpdateNotificationSettings = onUpdateNotificationSettings,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onSendTestNotification = onSendTestNotification,
                        onSendTestAlert = onSendTestAlert,
                        onSaveCustomPreset = onSaveCustomPreset,
                        onApplyCustomPreset = onApplyCustomPreset,
                        onClearCustomPreset = onClearCustomPreset,
                        onUpdateAutoSaveOnChange = onUpdateAutoSaveOnChange,
                        onOpenFullDesignStudio = { onNavigateToTarget("ENTERPRISE") }
                    )
                }
            }
        }
    }

    if (showMemoryDialog) {
        OmaMemoryEditorDialog(
            existing = editingMemory,
            onDismiss = { showMemoryDialog = false },
            onSave = onSaveMemory
        )
    }

    if (showNotificationsDialog) {
        NotificationCenterDialog(
            notifications = notifications,
            onDismiss = { showNotificationsDialog = false },
            onMarkRead = onMarkNotificationRead,
            onMarkAllRead = onMarkAllNotificationsRead,
            onDelete = onDeleteNotification,
            onClearAll = onClearAllNotifications,
            onNavigateToTarget = onNavigateToTarget
        )
    }
}

@Composable
private fun OmaOverviewPane(
    personaName: String,
    projects: List<WorkspaceProjectEntity>,
    activeProject: WorkspaceProjectEntity?,
    projectTasks: List<WorkspaceTaskEntity>,
    accountTasks: List<WorkspaceTaskEntity>,
    accountOpsRuns: List<AutonomousOpsRunEntity>,
    workforce: List<WorkforceAgentEntity>,
    gitAccounts: List<GitHubAccountEntity>,
    platforms: List<ConnectedPlatformEntity>,
    detectedGgufModels: List<DetectedGgufModel>,
    activeBridgeModel: DetectedGgufModel?,
    ledgerVerification: LedgerVerificationReport?,
    webState: WebServerState,
    settings: SovereignSettings,
    omaMemories: List<OmaMemoryEntity>,
    agentCommandLogs: List<AgentCommandLogEntity>,
    agentStatusLogs: List<AgentStatusLogEntity>,
    isOmaBusy: Boolean,
    isPlatformSaving: Boolean,
    systemResources: SystemResourceSnapshot,
    isResourceMonitorPaused: Boolean,
    activeAutonomousWorkers: Int,
    onToggleResourceMonitorPaused: () -> Unit,
    networkEgress: NetworkEgressSnapshot,
    onRefreshNetworkEgress: () -> Unit,
    onResetNetworkEgress: () -> Unit,
    onEngageAirGapFromEgress: () -> Unit,
    onUpdateEgressAlertThreshold: (Long) -> Unit,
    isAutoSetupRunning: Boolean,
    onRunAiAutoSetup: () -> Unit,
    onNotify: (String) -> Unit,
    onSavePlatformWide: () -> Unit,
    onClearCommandLogs: () -> Unit,
    onClearStatusLogs: () -> Unit,
    onQuickCommand: (String) -> Unit,
    onOpenCommandTab: () -> Unit,
    onNavigateToTarget: (String) -> Unit
) {
    val ledgerIntact = ledgerVerification?.isIntact != false
    val enabledAgents = workforce.count { it.enabled }
    val openTasks = projectTasks.count { it.status != "DONE" }
    val healthScore = remember(ledgerIntact, settings.airGapEnforced, settings.autoBackupEnabled, omaMemories.size, enabledAgents) {
        var score = 45
        if (ledgerIntact) score += 25
        if (settings.airGapEnforced) score += 10
        if (settings.autoBackupEnabled) score += 10
        if (omaMemories.isNotEmpty()) score += 5
        if (enabledAgents > 0) score += 5
        score.coerceIn(0, 100)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Operations Arc Card
        item {
            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OperationsHealthArc(
                        score = healthScore,
                        accent = if (ledgerIntact) MaterialTheme.colorScheme.primary else CrimsonLock,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Autonomous Operations",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Single-user command pipeline routing directly from You → $personaName → every workspace, agent, vault & setting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenCommandTab,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("oma_open_command_cta")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Command $personaName", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { onQuickCommand("Run full system health audit and verify SHA-256 ledger") },
                                enabled = !isOmaBusy,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("oma_quick_audit_button")
                            ) {
                                Text("Audit", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Zero-Touch Instant Web URL & AI Self-Setup Card
        item {
            val context = LocalContext.current
            val clipboard = LocalClipboardManager.current
            SovereignCard(modifier = Modifier.fillMaxWidth().testTag("instant_web_url_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Instant Phone Web URL",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            StatusBeaconPill(
                                label = if (webState.isRunning) "LIVE" else "STARTING",
                                accentColor = if (webState.isRunning) SovereignEmerald else AmberSignal
                            )
                        }
                        Text(
                            text = if (webState.isRunning) {
                                "${webState.loopbackUrl} · auto-authenticated for Chrome / Samsung Internet (no PC needed)"
                            } else {
                                "Tap AI Auto-Setup to launch your private on-device Web URL."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(webState.instantAccessUrl))
                            onNotify("Copied auto-login Web URL: ${webState.loopbackUrl}")
                        },
                        enabled = webState.isRunning,
                        modifier = Modifier.size(48.dp).testTag("copy_instant_web_url_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy instant Web URL",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (!webState.isRunning) {
                                onRunAiAutoSetup()
                            } else {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webState.instantAccessUrl)))
                                }.onFailure {
                                    onNotify("Open ${webState.loopbackUrl} in your phone browser")
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("open_instant_web_app_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Web URL", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onRunAiAutoSetup,
                        enabled = !isAutoSetupRunning,
                        modifier = Modifier.weight(1f).testTag("run_ai_auto_setup_button")
                    ) {
                        if (isAutoSetupRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isAutoSetupRunning) "Setting Up…" else "AI Auto-Setup",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        // Minimalist 2x2 KPI Telemetry Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMinimalTile(
                        title = "Workspaces",
                        value = "${projects.size}",
                        subtitle = "$openTasks active task(s)",
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onNavigateToTarget("WORKSPACE") },
                        modifier = Modifier.weight(1f)
                    )
                    KpiMinimalTile(
                        title = "AI Fleet",
                        value = "$enabledAgents/${workforce.size}",
                        subtitle = activeBridgeModel?.fileName?.take(18) ?: "${detectedGgufModels.size} GGUF local",
                        accent = MaterialTheme.colorScheme.secondary,
                        onClick = { onNavigateToTarget("OPERATOR") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMinimalTile(
                        title = "Connections",
                        value = "${gitAccounts.size} Git",
                        subtitle = "${platforms.size} platform(s) · ${if (settings.airGapEnforced) "Air-Gap ON" else "Egress Open"}",
                        accent = if (settings.airGapEnforced) SovereignEmerald else AmberSignal,
                        onClick = { onNavigateToTarget("AI_OPS") },
                        modifier = Modifier.weight(1f)
                    )
                    KpiMinimalTile(
                        title = "Crypto Ledger",
                        value = if (ledgerIntact) "INTACT" else "ALERT",
                        subtitle = "${ledgerVerification?.totalEntries ?: 0} SHA-256 blocks",
                        accent = if (ledgerIntact) SovereignEmerald else CrimsonLock,
                        onClick = { onNavigateToTarget("ENTERPRISE") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Real-Time System Resource Monitor (CPU, RAM & Battery impact of autonomous agents)
        item {
            SystemResourceMonitorCard(
                snapshot = systemResources,
                activeAutonomousTasks = activeAutonomousWorkers,
                isPaused = isResourceMonitorPaused,
                onTogglePause = onToggleResourceMonitorPaused
            )
        }

        // Zero-Trust Per-Agent Network Usage & Outgoing Egress Monitor
        item {
            AgentNetworkEgressMonitorCard(
                snapshot = networkEgress,
                onRefreshTrafficStats = onRefreshNetworkEgress,
                onResetCounters = onResetNetworkEgress,
                onEngageAirGapLock = onEngageAirGapFromEgress,
                onUpdateAlertThreshold = onUpdateEgressAlertThreshold
            )
        }

        // Quick Autonomous Actions & Direct Jumps
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Quick Actions",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionPill(
                        if (isPlatformSaving) "Saving…" else "Save All",
                        Icons.Default.Save
                    ) {
                        onSavePlatformWide()
                    }
                    QuickActionPill("Backup Now", Icons.Default.Backup) {
                        onQuickCommand("Run backup now")
                    }
                    QuickActionPill("Re-Seal Tokens", Icons.Default.VerifiedUser) {
                        onQuickCommand("Re-seal all encrypted tokens")
                    }
                    QuickActionPill(
                        if (webState.isRunning) "Web IDE Live" else "Web IDE",
                        Icons.Default.Public
                    ) {
                        onNavigateToTarget("WEB_BRIDGE")
                    }
                    QuickActionPill("Customize Theme", Icons.Default.Palette) {
                        onNavigateToTarget("ENTERPRISE")
                    }
                }
            }
        }

        // Visual Performance & Activity Summary (Agent Efficiency & Task Completion Charts)
        item {
            PerformanceActivityChartsCard(
                commandLogs = agentCommandLogs,
                tasks = accountTasks,
                opsRuns = accountOpsRuns
            )
        }

        // Pinned Persistent Memory Snapshot
        if (omaMemories.isNotEmpty()) {
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Active Memory Rules (${omaMemories.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${omaMemories.count { it.pinned }} pinned",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        omaMemories.take(3).forEach { mem ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (mem.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mem.memoryKey, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        mem.memoryValue,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Expandable Command Audit Log (timestamps, status pills, expandable full trace)
        item {
            ExpandableCommandLogCard(
                logs = agentCommandLogs,
                onClearLogs = onClearCommandLogs
            )
        }

        // Agent Status Log (live status beacons + chronological lifecycle transitions)
        item {
            AgentStatusLogCard(
                statusLogs = agentStatusLogs,
                onClearLogs = onClearStatusLogs
            )
        }
    }
}

@Composable
private fun OperationsHealthArc(
    score: Int,
    accent: Color,
    trackColor: Color
) {
    Box(modifier = Modifier.size(88.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 8.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent,
                startAngle = 140f,
                sweepAngle = 260f * (score / 100f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$score%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "HEALTH",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun KpiMinimalTile(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(accent))
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun OmaCommandChatPane(
    personaName: String,
    messages: List<ParsedOmaMessage>,
    isBusy: Boolean,
    autonomyMode: String,
    onSendCommand: (String) -> Unit,
    onClearChat: () -> Unit
) {
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val quickPrompts = listOf(
        "Save all platform state",
        "Run full system health audit",
        "Create a Python project called PulseAPI and add task Build JWT verifier",
        "Remember always enforce strict sandbox and minimalist UI",
        "Create snapshot Pre-release checkpoint",
        "Switch theme to Preset 1",
        "Run backup now"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // Minimalist prompt suggestion ribbon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            quickPrompts.forEach { sample ->
                Surface(
                    onClick = { if (!isBusy) onSendCommand(sample) },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = sample.take(38) + if (sample.length > 38) "…" else "",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
            if (messages.size > 1) {
                TextButton(onClick = onClearChat) {
                    Text("Clear", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                OmaChatBubble(msg = msg, personaName = personaName)
            }
            if (isBusy) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            "$personaName executing internal operations ($autonomyMode)...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Direct $personaName in plain English…") },
                singleLine = false,
                maxLines = 4,
                modifier = Modifier.weight(1f).testTag("oma_command_input")
            )
            Button(
                onClick = {
                    val toSend = input.trim()
                    if (toSend.isNotEmpty()) {
                        input = ""
                        onSendCommand(toSend)
                    }
                },
                enabled = input.isNotBlank() && !isBusy,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier.testTag("oma_send_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send command", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun OmaChatBubble(
    msg: ParsedOmaMessage,
    personaName: String
) {
    val isUser = msg.senderRole == "USER"
    var showTrace by remember(msg.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                0.75.dp,
                if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
            ),
            modifier = Modifier.widthIn(max = 680.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isUser) "You" else msg.providerLabel.ifBlank { personaName },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (msg.actions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        msg.actions.forEach { act ->
                            val badgeColor = when (act.status) {
                                "EXECUTED" -> SovereignEmerald
                                "ADVISORY" -> ElectricCyan
                                else -> AmberSignal
                            }
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(0.75.dp, badgeColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = badgeColor,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${act.type.replace('_', ' ')} · ${act.target}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            act.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (msg.thinkingTrace.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable { showTrace = !showTrace }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            if (showTrace) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            if (showTrace) "Hide executive reasoning trace" else "Inspect executive reasoning trace",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showTrace) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = msg.thinkingTrace,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OmaMemoryVaultPane(
    memories: List<OmaMemoryEntity>,
    onAddClick: () -> Unit,
    onEditClick: (OmaMemoryEntity) -> Unit,
    onTogglePinned: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("ALL") }

    val filtered = remember(memories, query, categoryFilter) {
        memories.filter { m ->
            val catOk = categoryFilter == "ALL" || m.category.equals(categoryFilter, ignoreCase = true)
            val qOk = query.isBlank() ||
                m.memoryKey.contains(query, ignoreCase = true) ||
                m.memoryValue.contains(query, ignoreCase = true)
            catOk && qOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Persistent Memory Vault", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Cross-session rules, preferences, and architectural context remembered by OMa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onAddClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("oma_add_memory_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filter persistent memories…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("ALL", "PREFERENCE", "ARCHITECTURE", "PROJECT_RULE", "INTEGRATION", "WORKFLOW").forEach { cat ->
                    FilterChip(
                        selected = categoryFilter == cat,
                        onClick = { categoryFilter = cat },
                        label = { Text(cat.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No memories match this filter. Tell OMa \"Remember always ...\" in Command or tap Add.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { mem ->
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            StatusBeaconPill(mem.category.replace('_', ' '), MaterialTheme.colorScheme.primary)
                            Text(
                                mem.memoryKey,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row {
                            IconButton(onClick = { onTogglePinned(mem.id, !mem.pinned) }) {
                                Icon(
                                    if (mem.pinned) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = if (mem.pinned) "Unpin memory" else "Pin memory",
                                    tint = if (mem.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onEditClick(mem) }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit memory", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDelete(mem.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete memory", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Text(
                        mem.memoryValue,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Source: ${mem.source.replace('_', ' ')}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OmaControlsPane(
    settings: SovereignSettings,
    hasNotificationPermission: Boolean,
    onUpdateOmaSettings: (Boolean, String, String, String, Boolean) -> Unit,
    onUpdateNotificationSettings: (Boolean, Boolean, Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSendTestNotification: () -> Unit,
    onSendTestAlert: (String) -> Unit,
    onSaveCustomPreset: (Int, String, DesignCustomization) -> Unit,
    onApplyCustomPreset: (CustomColorPresetSlot) -> Unit,
    onClearCustomPreset: (Int) -> Unit,
    onUpdateAutoSaveOnChange: (Boolean, Long) -> Unit,
    onOpenFullDesignStudio: () -> Unit
) {
    var omaEnabled by remember(settings.omaEnabled) { mutableStateOf(settings.omaEnabled) }
    var personaName by remember(settings.omaPersonaName) { mutableStateOf(settings.omaPersonaName) }
    var autonomyMode by remember(settings.omaAutonomyMode) { mutableStateOf(settings.omaAutonomyMode) }
    var systemDirective by remember(settings.omaSystemDirective) { mutableStateOf(settings.omaSystemDirective) }
    var autoMemory by remember(settings.omaAutoMemoryExtraction) { mutableStateOf(settings.omaAutoMemoryExtraction) }

    var notifEnabled by remember(settings.notificationsEnabled) { mutableStateOf(settings.notificationsEnabled) }
    var notifyTaskComplete by remember(settings.notifyOnTaskComplete) { mutableStateOf(settings.notifyOnTaskComplete) }
    var notifyCriticalErrors by remember(settings.notifyOnCriticalErrors) { mutableStateOf(settings.notifyOnCriticalErrors) }
    var notifyManualInput by remember(settings.notifyOnManualInput) { mutableStateOf(settings.notifyOnManualInput) }
    var notifyOma by remember(settings.notifyOnOmaActions) { mutableStateOf(settings.notifyOnOmaActions) }
    var notifySecurity by remember(settings.notifyOnSecurityAlerts) { mutableStateOf(settings.notifyOnSecurityAlerts) }
    var notifyBackups by remember(settings.notifyOnBackups) { mutableStateOf(settings.notifyOnBackups) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // OMa Autonomy & Persona Settings
        item {
            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("OMa Operations Manager", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Configure persona, autonomy authority, and executive system prompt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = omaEnabled, onCheckedChange = { omaEnabled = it })
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = personaName,
                    onValueChange = { personaName = it },
                    label = { Text("Manager Persona Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("oma_persona_input")
                )
                Spacer(Modifier.height(12.dp))
                Text("Autonomy Authority", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "FULL_AUTONOMOUS" to "Full Autonomous",
                        "SUPERVISED" to "Supervised",
                        "ADVISORY" to "Advisory Only"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = autonomyMode == mode,
                            onClick = { autonomyMode = mode },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("oma_mode_${mode.lowercase(Locale.US)}")
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = systemDirective,
                    onValueChange = { systemDirective = it },
                    label = { Text("Executive System Directive") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Extract Persistent Memories", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Automatically capture preferences mentioned in chat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoMemory, onCheckedChange = { autoMemory = it })
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        onUpdateOmaSettings(omaEnabled, personaName, autonomyMode, systemDirective, autoMemory)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("oma_save_controls_button")
                ) {
                    Text("Save OMa Controls")
                }
            }
        }

        // System-Level Device Notification Service Settings
        item {
            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Device Notification Service", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            StatusBeaconPill(
                                label = if (hasNotificationPermission && notifEnabled) "ACTIVE" else if (!hasNotificationPermission) "GRANT OS" else "MUTED",
                                accentColor = if (hasNotificationPermission && notifEnabled) SovereignEmerald else AmberSignal
                            )
                        }
                        Text(
                            "System-level Android alerts for major task completions, critical agent errors, and manual input gates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = notifEnabled, onCheckedChange = { notifEnabled = it })
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier.fillMaxWidth().testTag("oma_request_notif_permission")
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Grant Android System Notification Permission")
                    }
                }

                Spacer(Modifier.height(10.dp))
                NotificationToggleRow("Major Task Completions", notifyTaskComplete) { notifyTaskComplete = it }
                NotificationToggleRow("Critical Errors & Integrity Faults", notifyCriticalErrors) { notifyCriticalErrors = it }
                NotificationToggleRow("Manual Input & Approval Required", notifyManualInput) { notifyManualInput = it }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                NotificationToggleRow("OMa Routine Executions", notifyOma) { notifyOma = it }
                NotificationToggleRow("Zero-Trust Security & Ledger Alerts", notifySecurity) { notifySecurity = it }
                NotificationToggleRow("6-Hour Backup Confirmations", notifyBackups) { notifyBackups = it }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        onUpdateNotificationSettings(
                            notifEnabled,
                            notifyOma,
                            notifySecurity,
                            notifyBackups,
                            notifyTaskComplete,
                            notifyCriticalErrors,
                            notifyManualInput
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("oma_save_notif_button")
                ) {
                    Text("Save Notification Channels")
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSendTestAlert(SovereignNotificationManager.CATEGORY_TASK_COMPLETE) },
                        modifier = Modifier.testTag("oma_test_notif_button")
                    ) {
                        Text("Test Task", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onSendTestAlert(SovereignNotificationManager.CATEGORY_CRITICAL_ERROR) },
                        modifier = Modifier.testTag("oma_test_error_notif_button")
                    ) {
                        Text("Test Error", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onSendTestAlert(SovereignNotificationManager.CATEGORY_MANUAL_INPUT) },
                        modifier = Modifier.testTag("oma_test_input_notif_button")
                    ) {
                        Text("Test Input", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // User-Custom 4-Slot Theme Templates (Empty by Default)
        item {
            SovereignCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Custom Color Templates (4 Slots)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Fill any of your 4 personal slots in Design Studio or save/apply your templates directly here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onOpenFullDesignStudio) {
                        Text("Design Studio")
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-save on change", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "Debounces local DataStore writes (${settings.autoSaveDebounceMs}ms) to save battery & disk I/O.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoSaveOnChange,
                        onCheckedChange = { onUpdateAutoSaveOnChange(it, settings.autoSaveDebounceMs) },
                        modifier = Modifier.testTag("oma_auto_save_on_change_switch")
                    )
                }
                Spacer(Modifier.height(12.dp))
                CustomColorPresetsGrid(
                    presets = settings.customColorPresets,
                    activeDesign = settings.design,
                    onSaveToSlot = { idx, name -> onSaveCustomPreset(idx, name, settings.design) },
                    onApplySlot = onApplyCustomPreset,
                    onClearSlot = onClearCustomPreset
                )
            }
        }
    }
}

@Composable
private fun NotificationToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
