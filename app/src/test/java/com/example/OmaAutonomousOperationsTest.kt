package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FileSandboxManager
import com.example.data.local.SovereignIdeDatabase
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.ai.OmaInternalControlBridge
import com.example.engine.ai.OperationsManagerEngine
import com.example.engine.telemetry.SovereignNotificationManager
import com.example.ui.theme.CustomColorPresetSlot
import com.example.ui.theme.DesignCustomization
import com.example.ui.theme.PlatformFontOption
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OmaAutonomousOperationsTest {

    private lateinit var context: Context
    private lateinit var db: SovereignIdeDatabase
    private lateinit var repository: SovereignIdeRepository
    private lateinit var notificationManager: SovereignNotificationManager
    private lateinit var omaEngine: OperationsManagerEngine
    private var accountId: Long = 1L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SovereignIdeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val sandbox = FileSandboxManager(context)
        repository = SovereignIdeRepository(db, sandbox)
        notificationManager = SovereignNotificationManager(context, repository)
        omaEngine = OperationsManagerEngine(repository, notificationManager)
        accountId = runBlocking { repository.ensureEnterpriseSeedData() }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun omaExecutesFullAutonomousPipelineAcrossMemoryProjectsTasksSnapshotsThemeAndAudit() = runBlocking {
        var selectedProjectId: Long? = repository.getProjectsForAccountOnce(accountId).firstOrNull()?.id
        var appliedThemePreset: String? = null
        var airGapState = true
        var backupInvoked = false
        var delegatedPrompt: String? = null

        val bridge = object : OmaInternalControlBridge {
            override suspend fun onSelectProject(projectId: Long) {
                selectedProjectId = projectId
            }

            override suspend fun onUpdateAirGap(enabled: Boolean) {
                airGapState = enabled
            }

            override suspend fun onApplyThemePreset(presetName: String, design: DesignCustomization) {
                appliedThemePreset = presetName
            }

            override suspend fun onTriggerBackupNow(): String {
                backupInvoked = true
                return "Compressed ZIP archive sealed."
            }

            override suspend fun onToggleWebBridge(start: Boolean): String =
                if (start) "Started" else "Stopped"

            override suspend fun onDelegateCodeTaskToOperator(projectId: Long, prompt: String): String {
                delegatedPrompt = prompt
                return "Delegated to Operator"
            }
        }

        val velvetPreset = CustomColorPresetSlot(
            slotIndex = 0,
            name = "Velvet Nocturne",
            design = DesignCustomization(
                primaryHex = "#C084FC",
                secondaryHex = "#94A3B8",
                canvasHex = "#0B0814",
                surfaceHex = "#161124",
                accentHex = "#F472B6",
                fontOption = PlatformFontOption.TIMES_NEW_ROMAN,
                fontSizeSp = 11
            )
        )
        val fullAutoSettings = SovereignSettings(
            omaEnabled = true,
            omaPersonaName = "OMa",
            omaAutonomyMode = "FULL_AUTONOMOUS",
            omaAutoMemoryExtraction = true,
            customColorPresets = listOf(
                velvetPreset,
                CustomColorPresetSlot(1),
                CustomColorPresetSlot(2),
                CustomColorPresetSlot(3)
            )
        )

        // 1. Persistent Memory Capture
        val memResult = omaEngine.executeCommand(
            accountId = accountId,
            activeProjectId = selectedProjectId,
            rawPrompt = "Remember always enforce strict sandbox and minimalist UI",
            settings = fullAutoSettings,
            bridge = bridge
        )
        assertTrue(memResult.actions.any { it.type == "MEMORY_SAVE" && it.status == "EXECUTED" })
        val memories = repository.getOmaMemoriesOnce(accountId)
        assertTrue(memories.any { it.memoryValue.contains("strict sandbox", ignoreCase = true) && it.pinned })

        // 2. Chained Workspace Provisioning + Containerized Task Creation
        val projResult = omaEngine.executeCommand(
            accountId = accountId,
            activeProjectId = selectedProjectId,
            rawPrompt = "Create a Python project called PulseAPI and add task Build JWT verifier",
            settings = fullAutoSettings,
            bridge = bridge
        )
        assertTrue(projResult.actions.any { it.type == "PROJECT_CREATE" && it.status == "EXECUTED" })
        assertTrue(projResult.actions.any { it.type == "TASK_CREATE" && it.status == "EXECUTED" })
        val createdProjectId = projResult.switchedProjectId
        assertNotNull(createdProjectId)
        assertEquals(createdProjectId, selectedProjectId)

        val pulseProject = repository.getProjectById(createdProjectId!!)
        assertEquals("PulseAPI", pulseProject?.name)
        val pulseFiles = repository.getFilesOnce(createdProjectId)
        assertTrue("Expected scaffolded Python files", pulseFiles.isNotEmpty())
        val pulseTasks = repository.getTasksForProjectOnce(createdProjectId)
        assertTrue(pulseTasks.any { it.title.contains("Build JWT verifier", ignoreCase = true) })

        // 3. Snapshot + Backup + User Custom Theme Preset + System Health Audit
        val opsResult = omaEngine.executeCommand(
            accountId = accountId,
            activeProjectId = selectedProjectId,
            rawPrompt = "Create snapshot Release Alpha, switch theme to Velvet Nocturne, run backup now, and audit health",
            settings = fullAutoSettings,
            bridge = bridge
        )
        assertTrue(opsResult.actions.any { it.type == "SNAPSHOT" && it.status == "EXECUTED" })
        assertTrue(opsResult.actions.any { it.type == "THEME_APPLY" && it.status == "EXECUTED" })
        assertTrue(opsResult.actions.any { it.type == "BACKUP_EXPORT" && it.status == "EXECUTED" })
        assertTrue(opsResult.actions.any { it.type == "SYSTEM_AUDIT" && it.status == "EXECUTED" })
        assertEquals("Velvet Nocturne", appliedThemePreset)
        assertTrue(backupInvoked)

        // 4. Air-Gap policy shift & coding delegation
        val delegateResult = omaEngine.executeCommand(
            accountId = accountId,
            activeProjectId = selectedProjectId,
            rawPrompt = "Disable air-gap and build a health endpoint",
            settings = fullAutoSettings,
            bridge = bridge
        )
        assertTrue(delegateResult.actions.any { it.type == "AIR_GAP_POLICY" && it.status == "EXECUTED" })
        assertTrue(delegateResult.actions.any { it.type == "OPERATOR_DELEGATE" && it.status == "EXECUTED" })
        assertEquals(false, airGapState)
        assertNotNull(delegatedPrompt)
        assertEquals("OPERATOR", delegateResult.navigateTo)

        // 5. Verify SHA-256 Cryptographic Audit Ledger integrity & Unified Notifications persisted
        val ledgerReport = repository.verifyCryptoAuditLedgerIntegrity()
        assertTrue("SHA-256 audit ledger must remain 100% intact", ledgerReport.isIntact)
        assertTrue(ledgerReport.totalEntries >= 5)

        val notifications = repository.getNotificationsOnce()
        assertTrue("OMa executions must emit local notifications", notifications.size >= 4)
    }

    @Test
    fun omaAdvisoryModePlansWithoutMutatingInternalState() = runBlocking {
        val initialProjects = repository.getProjectsForAccountOnce(accountId).size
        val advisorySettings = SovereignSettings(
            omaEnabled = true,
            omaPersonaName = "OMa",
            omaAutonomyMode = "ADVISORY",
            omaAutoMemoryExtraction = false
        )

        val result = omaEngine.executeCommand(
            accountId = accountId,
            activeProjectId = repository.getProjectsForAccountOnce(accountId).firstOrNull()?.id,
            rawPrompt = "Create a Kotlin project called AdvisoryCheck and add task Verify zero mutations",
            settings = advisorySettings,
            bridge = null
        )

        assertTrue(result.actions.any { it.type == "PROJECT_CREATE" && it.status == "ADVISORY" })
        assertTrue(result.actions.any { it.type == "TASK_CREATE" && it.status == "ADVISORY" })
        val afterProjects = repository.getProjectsForAccountOnce(accountId).size
        assertEquals("Advisory mode must not create workspaces", initialProjects, afterProjects)
    }
}
