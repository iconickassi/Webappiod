package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AgentCommandLogEntity
import com.example.data.local.AutonomousOpsRunEntity
import com.example.data.local.FileSandboxManager
import com.example.data.local.SovereignIdeDatabase
import com.example.data.local.WorkspaceTaskEntity
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.ai.OperationsManagerEngine
import com.example.engine.analytics.AgentPerformanceAnalytics
import com.example.engine.analytics.PerformanceTimeWindow
import com.example.engine.telemetry.SovereignNotificationManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PerformanceAnalyticsAndNotificationServiceTest {

    private lateinit var app: Application
    private lateinit var dbName: String
    private lateinit var db: SovereignIdeDatabase
    private lateinit var repository: SovereignIdeRepository
    private lateinit var notificationService: SovereignNotificationManager
    private lateinit var omaEngine: OperationsManagerEngine
    private var accountId: Long = 1L

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        dbName = "test_perf_notif_${System.nanoTime()}.db"
        db = Room.databaseBuilder(app, SovereignIdeDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        repository = SovereignIdeRepository(db, FileSandboxManager(app))
        notificationService = SovereignNotificationManager(app, repository)
        omaEngine = OperationsManagerEngine(repository, notificationService)
        accountId = runBlocking { repository.ensureEnterpriseSeedData() }
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        app.deleteDatabase(dbName)
    }

    @Test
    fun performanceAnalyticsComputesEfficiencyTaskCompletionRatesAndAgentBreakdownsOverTime() {
        val now = 1_750_000_000_000L
        val hour = 3_600_000L

        val logs = listOf(
            // Earlier bucket: 1 success, 1 failed (50% efficiency)
            AgentCommandLogEntity(
                accountId = 1L,
                agentName = "OMa",
                actionType = "SYSTEM_AUDIT",
                status = "SUCCESS",
                detailSummary = "Audit passed",
                durationMs = 40L,
                createdAt = now - 18 * hour
            ),
            AgentCommandLogEntity(
                accountId = 1L,
                agentName = "OMa",
                actionType = "GIT_PUSH",
                status = "FAILED",
                detailSummary = "Air-gap blocked",
                durationMs = 80L,
                createdAt = now - 17 * hour
            ),
            // Recent bucket: 2 successes by Primary Operator + OMa (100% efficiency -> positive trend!)
            AgentCommandLogEntity(
                accountId = 1L,
                agentName = "Aegis Primary Operator",
                actionType = "OPERATOR_FILE_PATCH",
                status = "SUCCESS",
                detailSummary = "Built dashboard component",
                durationMs = 120L,
                createdAt = now - 2 * hour
            ),
            AgentCommandLogEntity(
                accountId = 1L,
                agentName = "OMa",
                actionType = "PLATFORM_SAVE",
                status = "SUCCESS",
                detailSummary = "Platform saved",
                durationMs = 60L,
                createdAt = now - 1 * hour
            )
        )

        val opsRuns = listOf(
            AutonomousOpsRunEntity(
                accountId = 1L,
                projectId = 1L,
                pipelineType = "FULL_CICD_RELEASE",
                title = "Release Pipeline",
                initiatedBy = "OPS_CONSOLE",
                assignedAgent = "Forge GitHub DevOps",
                status = "SUCCEEDED",
                summary = "Completed cleanly",
                createdAt = now - 3 * hour,
                completedAt = now - 3 * hour + 200L
            )
        )

        val tasks = listOf(
            WorkspaceTaskEntity(
                accountId = 1L,
                projectId = 1L,
                title = "Build Analytics Engine",
                status = "DONE",
                createdAt = now - 20 * hour,
                updatedAt = now - 10 * hour
            ),
            WorkspaceTaskEntity(
                accountId = 1L,
                projectId = 1L,
                title = "Wire System Notification Channels",
                status = "DONE",
                createdAt = now - 12 * hour,
                updatedAt = now - 2 * hour
            ),
            WorkspaceTaskEntity(
                accountId = 1L,
                projectId = 1L,
                title = "Ship Production Build",
                status = "IN_PROGRESS",
                createdAt = now - 5 * hour,
                updatedAt = now - 1 * hour
            )
        )

        val summary24h = AgentPerformanceAnalytics.computeSummary(
            commandLogs = logs,
            tasks = tasks,
            opsRuns = opsRuns,
            window = PerformanceTimeWindow.HOURS_24,
            nowMs = now
        )

        assertEquals(6, summary24h.buckets.size)
        assertEquals(5, summary24h.totalActionsCount)
        assertEquals(4, summary24h.successfulActionsCount)
        assertEquals(1, summary24h.failedOrBlockedCount)
        assertEquals(80, summary24h.overallEfficiencyPct)
        assertEquals(2, summary24h.completedTasksCount)
        assertEquals(3, summary24h.totalTasksCount)
        assertEquals(67, summary24h.overallTaskCompletionPct)
        assertTrue("Expected positive efficiency trend delta", summary24h.efficiencyDeltaPct > 0)
        assertEquals(100L, summary24h.avgLatencyMs)

        // Agent breakdowns should include OMa, Primary Operator, and Forge GitHub DevOps
        assertEquals(3, summary24h.agentBreakdowns.size)
        val omaBreakdown = summary24h.agentBreakdowns.first { it.agentName == "OMa" }
        assertEquals(3, omaBreakdown.totalActions)
        assertEquals(67, omaBreakdown.efficiencyPct)

        // 7D and ALL_TIME windows should also generate valid bucket series
        val summary7d = AgentPerformanceAnalytics.computeSummary(logs, tasks, opsRuns, PerformanceTimeWindow.DAYS_7, now)
        assertEquals(7, summary7d.buckets.size)
        assertEquals(80, summary7d.overallEfficiencyPct)

        val summaryAll = AgentPerformanceAnalytics.computeSummary(logs, tasks, opsRuns, PerformanceTimeWindow.ALL_TIME, now)
        assertEquals(6, summaryAll.buckets.size)
        assertEquals(67, summaryAll.overallTaskCompletionPct)
    }

    @Test
    fun systemNotificationServiceRegistersHighPriorityChannelsAndDispatchesAllThreeAlertTypes() = runBlocking {
        val sysManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowSys = Shadows.shadowOf(sysManager)

        // 1. Verify all 3 core autonomous agent channels are registered with proper importance
        val taskChannel = sysManager.getNotificationChannel(SovereignNotificationManager.CHANNEL_TASK_COMPLETE)
        val errorChannel = sysManager.getNotificationChannel(SovereignNotificationManager.CHANNEL_CRITICAL_ERROR)
        val inputChannel = sysManager.getNotificationChannel(SovereignNotificationManager.CHANNEL_MANUAL_INPUT)

        assertNotNull("Major Task channel must be registered", taskChannel)
        assertNotNull("Critical Error channel must be registered", errorChannel)
        assertNotNull("Manual Input channel must be registered", inputChannel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, errorChannel.importance)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, inputChannel.importance)

        val settings = SovereignSettings(
            notificationsEnabled = true,
            notifyOnTaskComplete = true,
            notifyOnCriticalErrors = true,
            notifyOnManualInput = true
        )

        // 2. Dispatch all three system-level device alerts
        val taskReceipt = notificationService.notifyMajorTaskCompleted(
            accountId = accountId,
            agentName = "Aegis Primary Operator",
            taskTitle = "Build Performance Charts",
            summary = "Generated and applied 3 files cleanly.",
            actionTarget = "OPERATOR",
            settings = settings
        )
        val errorReceipt = notificationService.notifyCriticalError(
            accountId = accountId,
            agentName = "Autonomous DevOps",
            errorTitle = "Pipeline Blocked",
            errorDetails = "Zero-Trust firewall blocked unverified webhook target.",
            actionTarget = "AI_OPS",
            settings = settings
        )
        val inputReceipt = notificationService.notifyManualInputRequired(
            accountId = accountId,
            agentName = "Forge GitHub DevOps",
            promptTitle = "Approve Release PR",
            reason = "Supervised approval policy requires manual confirmation before push.",
            actionTarget = "AI_OPS",
            settings = settings
        )

        assertTrue(taskReceipt.postedToSystemTray)
        assertTrue(errorReceipt.postedToSystemTray)
        assertTrue(inputReceipt.postedToSystemTray)
        assertEquals(SovereignNotificationManager.CHANNEL_TASK_COMPLETE, taskReceipt.channelId)
        assertEquals(SovereignNotificationManager.CHANNEL_CRITICAL_ERROR, errorReceipt.channelId)
        assertEquals(SovereignNotificationManager.CHANNEL_MANUAL_INPUT, inputReceipt.channelId)

        val postedNotifications = shadowSys.allNotifications
        assertTrue("Expected at least 3 OS notifications posted", postedNotifications.size >= 3)
        assertTrue(postedNotifications.any { it.channelId == SovereignNotificationManager.CHANNEL_TASK_COMPLETE })
        assertTrue(postedNotifications.any { it.channelId == SovereignNotificationManager.CHANNEL_CRITICAL_ERROR })
        assertTrue(postedNotifications.any { it.channelId == SovereignNotificationManager.CHANNEL_MANUAL_INPUT })

        // 3. Verify category toggle mutes OS banner while keeping Room Notification Center audit trail
        val mutedErrorReceipt = notificationService.notifyCriticalError(
            accountId = accountId,
            agentName = "OMa",
            errorTitle = "Muted Error Test",
            errorDetails = "Should log locally without posting OS banner.",
            actionTarget = "OMA",
            settings = settings.copy(notifyOnCriticalErrors = false)
        )
        assertFalse("Muted category must not post to OS tray", mutedErrorReceipt.postedToSystemTray)

        // 4. Verify OMa Advisory Mode triggers MANUAL_INPUT alert automatically
        val projectId = repository.getProjectsForAccountOnce(accountId).first().id
        omaEngine.executeCommand(
            accountId = accountId,
            activeProjectId = projectId,
            rawPrompt = "Create a Python project called AlertCheckApp",
            settings = settings.copy(omaAutonomyMode = "ADVISORY"),
            bridge = null
        )

        val persisted = repository.getNotificationsOnce()
        assertTrue(persisted.any { it.category == SovereignNotificationManager.CATEGORY_TASK_COMPLETE })
        assertTrue(persisted.any { it.category == SovereignNotificationManager.CATEGORY_CRITICAL_ERROR })
        assertTrue(
            "Expected OMa Advisory mode to emit MANUAL_INPUT alert",
            persisted.any { it.category == SovereignNotificationManager.CATEGORY_MANUAL_INPUT && it.message.contains("Advisory Mode", ignoreCase = true) }
        )
    }
}
