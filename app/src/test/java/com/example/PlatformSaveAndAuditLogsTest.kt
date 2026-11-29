package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FileSandboxManager
import com.example.data.local.SovereignIdeDatabase
import com.example.data.preferences.DebouncedSettingsWriter
import com.example.data.preferences.SovereignPreferencesRepository
import com.example.data.preferences.SovereignSettings
import com.example.data.repository.BoilerplateFileSpec
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.ai.AutonomousAgentEngine
import com.example.engine.ai.LocalLlmClient
import com.example.engine.ai.OmaInternalControlBridge
import com.example.engine.ai.OperationsManagerEngine
import com.example.engine.telemetry.SovereignNotificationManager
import com.example.ui.theme.CornerStyleOption
import com.example.ui.theme.CustomColorPresetSlot
import com.example.ui.theme.DesignCustomization
import com.example.ui.theme.PlatformFontOption
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlatformSaveAndAuditLogsTest {

    private lateinit var context: Context
    private lateinit var dbName: String
    private lateinit var db: SovereignIdeDatabase
    private lateinit var sandbox: FileSandboxManager
    private lateinit var repository: SovereignIdeRepository
    private lateinit var prefsRepo: SovereignPreferencesRepository
    private lateinit var notificationManager: SovereignNotificationManager
    private lateinit var omaEngine: OperationsManagerEngine
    private lateinit var operatorEngine: AutonomousAgentEngine
    private var accountId: Long = 1L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbName = "test_platform_save_${System.nanoTime()}.db"
        db = Room.databaseBuilder(context, SovereignIdeDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        sandbox = FileSandboxManager(context)
        repository = SovereignIdeRepository(db, sandbox)
        prefsRepo = SovereignPreferencesRepository(context)
        notificationManager = SovereignNotificationManager(context, repository)
        omaEngine = OperationsManagerEngine(repository, notificationManager)
        operatorEngine = AutonomousAgentEngine(repository, LocalLlmClient(repository))
        accountId = runBlocking { repository.ensureEnterpriseSeedData() }
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun expandableCommandLogAndAgentStatusLogTrackEveryAgentActionWithTimestampsAndStatus() = runBlocking {
        val projectId = repository.getProjectsForAccountOnce(accountId).first().id
        val settings = SovereignSettings(omaEnabled = true, omaPersonaName = "OMa", omaAutonomyMode = "FULL_AUTONOMOUS")

        // 1. Seeded bootstrap status & command logs must exist immediately
        val initialStatusLogs = repository.getAgentStatusLogsOnce(accountId)
        assertTrue("Expected initial ONLINE status for OMa", initialStatusLogs.any { it.agentName == "OMa" && it.currentStatus == "ONLINE" })
        assertTrue("Expected initial ONLINE status for Primary Operator", initialStatusLogs.any { it.agentName == "Aegis Primary Operator" && it.currentStatus == "ONLINE" })

        val initialCommandLogs = repository.getAgentCommandLogsOnce(accountId)
        assertTrue("Expected SYSTEM_BOOTSTRAP entry in command log", initialCommandLogs.any { it.actionType == "SYSTEM_BOOTSTRAP" && it.status == "SUCCESS" })

        // 2. Run OMa chained command (Memory + Project + Task + Audit)
        omaEngine.executeCommand(
            accountId = accountId,
            activeProjectId = projectId,
            rawPrompt = "Remember always verify audit logs, create a Python project called AuditCore and add task Harden endpoints, and audit health",
            settings = settings,
            bridge = null
        )

        // 3. Run OMa in Advisory mode to verify ADVISORY status logging
        omaEngine.executeCommand(
            accountId = accountId,
            activeProjectId = projectId,
            rawPrompt = "Create a Kotlin project called AdvisoryOnlyApp",
            settings = settings.copy(omaAutonomyMode = "ADVISORY"),
            bridge = null
        )

        // 4. Run Primary Operator directly to verify cross-agent command & status logging
        operatorEngine.executeOperatorCommand(
            accountId = accountId,
            projectId = projectId,
            prompt = "Create a dashboard status widget",
            attachments = emptyList(),
            activeFilePath = null,
            workforce = repository.getWorkforceOnce(accountId),
            settings = settings
        )

        val commandLogs = repository.getAgentCommandLogsOnce(accountId)
        assertTrue("Expected MEMORY_SAVE SUCCESS log", commandLogs.any { it.actionType == "MEMORY_SAVE" && it.status == "SUCCESS" && it.createdAt > 0L })
        assertTrue("Expected PROJECT_CREATE SUCCESS log", commandLogs.any { it.actionType == "PROJECT_CREATE" && it.status == "SUCCESS" && it.target == "AuditCore" })
        assertTrue("Expected TASK_CREATE SUCCESS log", commandLogs.any { it.actionType == "TASK_CREATE" && it.status == "SUCCESS" })
        assertTrue("Expected SYSTEM_AUDIT SUCCESS log", commandLogs.any { it.actionType == "SYSTEM_AUDIT" && it.status == "SUCCESS" })
        assertTrue("Expected ADVISORY log from Advisory mode", commandLogs.any { it.actionType == "PROJECT_CREATE" && it.status == "ADVISORY" })
        assertTrue("Expected Primary Operator command log entry", commandLogs.any { it.agentName == "Aegis Primary Operator" && it.status == "SUCCESS" && it.auditPayload.isNotBlank() })
        assertTrue("Every command log must have valid timestamp and positive latency", commandLogs.all { it.createdAt > 0L && it.durationMs >= 1L })

        val statusLogs = repository.getAgentStatusLogsOnce(accountId)
        assertTrue("Expected OMa EXECUTING transition", statusLogs.any { it.agentName == "OMa" && it.currentStatus == "EXECUTING" })
        assertTrue("Expected OMa COMPLETED transition", statusLogs.any { it.agentName == "OMa" && it.currentStatus == "COMPLETED" })
        assertTrue("Expected Primary Operator THINKING transition", statusLogs.any { it.agentName == "Aegis Primary Operator" && it.currentStatus == "THINKING" })
        assertTrue("Expected Primary Operator COMPLETED transition", statusLogs.any { it.agentName == "Aegis Primary Operator" && it.currentStatus == "COMPLETED" })
    }

    @Test
    fun platformWideSaveFlushesDirtyBuffersMirrorsSandboxPersistsSettingsAndSurvivesDatabaseReopen() = runBlocking {
        val projectId = repository.getProjectsForAccountOnce(accountId).first().id

        // 1. Mutate platform state across every subsystem:
        //    - Custom persistent memory
        //    - Custom boilerplate template
        //    - Custom design + OMa + notification preferences
        //    - Unsaved dirty editor buffer content
        repository.saveOmaMemory(
            accountId = accountId,
            category = "ARCHITECTURE",
            key = "Platform Save Verification Rule",
            value = "All dirty files and preferences must survive cold app restart.",
            pinned = true,
            source = "TEST"
        )
        repository.saveBoilerplateTemplate(
            accountId = accountId,
            name = "Verified Minimal Rust Stack",
            stackLabel = "RUST_SERVICE",
            description = "Saved across platform checkpoint test",
            defaultCategory = "BACKEND_API",
            defaultContainerProfile = "STRICT_SANDBOX",
            defaultVibeMode = "PRODUCTION_ENGINEER",
            rawFolders = listOf("src", "tests"),
            rawFiles = listOf(BoilerplateFileSpec("src/main.rs", "fn main() { println!(\"{{PROJECT_NAME}}\"); }"))
        )

        val customDesign = DesignCustomization(
            primaryHex = "#059669",
            secondaryHex = "#0284C7",
            canvasHex = "#F8FAFC",
            surfaceHex = "#FFFFFF",
            accentHex = "#D97706",
            fontOption = PlatformFontOption.EB_GARAMOND,
            cornerStyle = CornerStyleOption.ROUNDED,
            fontSizeSp = 11
        )
        val customSettings = SovereignSettings(
            activeAccountId = accountId,
            airGapEnforced = true,
            design = customDesign,
            omaPersonaName = "OMa Prime",
            omaAutonomyMode = "FULL_AUTONOMOUS",
            omaSystemDirective = "Strict verified persistence directive.",
            notificationsEnabled = true,
            notifyOnOmaActions = true,
            notifyOnSecurityAlerts = true,
            notifyOnBackups = false
        )

        val dirtyFilePath = "src/platform_saved.kt"
        val dirtyFileContent = "package sovereign\nfun checkpoint(): String = \"VERIFIED_PLATFORM_SAVE_OK\"\n"

        // 2. Execute Platform-Wide Save (flushing dirty file, mirroring disk sandbox, sealing snapshot, verifying SHA-256 ledger)
        val report = repository.executePlatformWideSave(
            accountId = accountId,
            activeProjectId = projectId,
            dirtyFilePath = dirtyFilePath,
            dirtyFileContent = dirtyFileContent,
            triggerSource = "TEST_PLATFORM_SAVE",
            sealSnapshot = true
        )
        prefsRepo.saveFullPlatformSettingsCheckpoint(
            settings = customSettings,
            savedAtMs = report.savedAtMs,
            saveSummary = report.summary
        )

        assertEquals(dirtyFilePath, report.flushedDirtyFile)
        assertTrue(report.verifiedFileCount >= 2)
        assertNotNull(report.snapshotCommitHash)
        assertTrue("SHA-256 audit ledger must remain intact after platform save", report.ledgerIntact)

        // Verify disk mirror in FileSandboxManager matches flushed dirty buffer verbatim
        val sandboxFile = sandbox.resolveConfinedFile(projectId, dirtyFilePath)
        assertTrue("Flushed file must exist on disk in local sandbox", sandboxFile.exists())
        assertEquals(dirtyFileContent, sandboxFile.readText())

        // Verify Platform Save Engine recorded both command log and SAVING -> COMPLETED status transitions
        val logsAfterSave = repository.getAgentCommandLogsOnce(accountId)
        assertTrue(logsAfterSave.any { it.actionType == "PLATFORM_SAVE" && it.status == "SUCCESS" })
        val statusAfterSave = repository.getAgentStatusLogsOnce(accountId)
        assertTrue(statusAfterSave.any { it.agentName == "Platform Save Engine" && it.currentStatus == "SAVING" })
        assertTrue(statusAfterSave.any { it.agentName == "Platform Save Engine" && it.currentStatus == "COMPLETED" })

        // 3. Verify OMa natural-language "save all" command triggers platform-wide save cleanly
        var bridgeSaved = false
        val omaSaveRes = omaEngine.executeCommand(
            accountId = accountId,
            activeProjectId = projectId,
            rawPrompt = "Save all platform state now",
            settings = customSettings,
            bridge = object : OmaInternalControlBridge {
                override suspend fun onSelectProject(projectId: Long) {}
                override suspend fun onUpdateAirGap(enabled: Boolean) {}
                override suspend fun onApplyThemePreset(presetName: String, design: DesignCustomization) {}
                override suspend fun onTriggerBackupNow(): String = "ok"
                override suspend fun onToggleWebBridge(start: Boolean): String = "ok"
                override suspend fun onDelegateCodeTaskToOperator(projectId: Long, prompt: String): String = "ok"
                override suspend fun onSavePlatformWide(): String {
                    bridgeSaved = true
                    return repository.executePlatformWideSave(accountId, projectId, triggerSource = "OMA_COMMAND").summary
                }
            }
        )
        assertTrue("OMa 'save all' must invoke onSavePlatformWide bridge", bridgeSaved)
        assertTrue(omaSaveRes.actions.any { it.type == "PLATFORM_SAVE" && it.status == "EXECUTED" })

        // 4. Cold-Restart Durability Verification: Close Room DB completely & reopen from disk!
        db.close()
        val reopenedDb = Room.databaseBuilder(context, SovereignIdeDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        try {
            val reopenedRepo = SovereignIdeRepository(reopenedDb, sandbox)

            val restoredFile = reopenedRepo.getFileByPath(projectId, dirtyFilePath)
            assertNotNull("Dirty file must persist after DB close & reopen", restoredFile)
            assertEquals(dirtyFileContent, restoredFile?.content)

            val restoredMemories = reopenedRepo.getOmaMemoriesOnce(accountId)
            assertTrue(restoredMemories.any { it.memoryKey == "Platform Save Verification Rule" && it.pinned })

            val restoredTemplates = reopenedRepo.getBoilerplateTemplatesOnce(accountId)
            assertTrue(restoredTemplates.any { it.entity.name == "Verified Minimal Rust Stack" })

            val restoredCmdLogs = reopenedRepo.getAgentCommandLogsOnce(accountId)
            assertTrue(restoredCmdLogs.any { it.actionType == "PLATFORM_SAVE" && it.status == "SUCCESS" })

            val restoredStatusLogs = reopenedRepo.getAgentStatusLogsOnce(accountId)
            assertTrue(restoredStatusLogs.any { it.agentName == "Platform Save Engine" && it.currentStatus == "COMPLETED" })

            val restoredLedger = reopenedRepo.verifyCryptoAuditLedgerIntegrity()
            assertTrue("Cryptographic audit ledger must stay 100% intact across cold restart", restoredLedger.isIntact)

            val restoredPrefs = prefsRepo.getSettingsOnce()
            assertEquals("OMa Prime", restoredPrefs.omaPersonaName)
            assertEquals("#F8FAFC", restoredPrefs.design.canvasHex)
            assertEquals(PlatformFontOption.EB_GARAMOND, restoredPrefs.design.fontOption)
            assertEquals(11, restoredPrefs.design.fontSizeSp)
            assertEquals(false, restoredPrefs.notifyOnBackups)
            assertEquals(report.savedAtMs, restoredPrefs.lastPlatformSaveAtMs)
        } finally {
            reopenedDb.close()
        }
    }

    @Test
    fun colorsFonts11spAndFourEmptyCustomPresetSlotsSaveAndClearReliably() = runBlocking {
        prefsRepo.resetToCleanProductionDefaults(preserveBackupEmail = true)
        val defaults = prefsRepo.getSettingsOnce()

        // 1. Default typography is Times New Roman (Tinos) at 11sp and all 4 custom color slots start empty
        assertEquals(PlatformFontOption.TIMES_NEW_ROMAN, defaults.design.fontOption)
        assertEquals(11, defaults.design.fontSizeSp)
        assertEquals(11, defaults.editorFontSizeSp)
        assertEquals(4, defaults.customColorPresets.size)
        assertTrue("All 4 custom color preset slots must start empty", defaults.customColorPresets.all { it.isEmpty })

        // 2. Save custom colors & Playfair Display font into active design and Slot 0 + Slot 2
        val midnightGold = DesignCustomization(
            primaryHex = "#D4AF37",
            secondaryHex = "#94A3B8",
            canvasHex = "#090B10",
            surfaceHex = "#141824",
            accentHex = "#F59E0B",
            fontOption = PlatformFontOption.PLAYFAIR_DISPLAY,
            cornerStyle = CornerStyleOption.SHARP,
            fontSizeSp = 11
        )
        val editorialIvory = DesignCustomization(
            primaryHex = "#1F2937",
            secondaryHex = "#6B7280",
            canvasHex = "#FAF7F2",
            surfaceHex = "#FFFFFF",
            accentHex = "#B45309",
            fontOption = PlatformFontOption.LIBRE_BASKERVILLE,
            cornerStyle = CornerStyleOption.BALANCED,
            fontSizeSp = 11
        )

        prefsRepo.updateDesignCustomization(midnightGold)
        prefsRepo.saveCustomColorPreset(0, "Midnight Gold", midnightGold)
        prefsRepo.saveCustomColorPreset(2, "Editorial Ivory", editorialIvory)

        val reloaded = prefsRepo.getSettingsOnce()
        assertEquals("#D4AF37", reloaded.design.primaryHex)
        assertEquals("#090B10", reloaded.design.canvasHex)
        assertEquals(PlatformFontOption.PLAYFAIR_DISPLAY, reloaded.design.fontOption)
        assertEquals(11, reloaded.design.fontSizeSp)
        assertEquals(CornerStyleOption.SHARP, reloaded.design.cornerStyle)

        val slot0 = reloaded.customColorPresets[0]
        val slot1 = reloaded.customColorPresets[1]
        val slot2 = reloaded.customColorPresets[2]
        val slot3 = reloaded.customColorPresets[3]
        assertFalse(slot0.isEmpty)
        assertEquals("Midnight Gold", slot0.displayTitle)
        assertEquals("#D4AF37", slot0.design?.primaryHex)
        assertTrue(slot1.isEmpty)
        assertFalse(slot2.isEmpty)
        assertEquals("Editorial Ivory", slot2.displayTitle)
        assertEquals(PlatformFontOption.LIBRE_BASKERVILLE, slot2.design?.fontOption)
        assertTrue(slot3.isEmpty)

        // 3. Clearing Slot 0 resets it back to empty while preserving Slot 2
        prefsRepo.clearCustomColorPreset(0)
        val afterClear = prefsRepo.getSettingsOnce()
        assertTrue(afterClear.customColorPresets[0].isEmpty)
        assertNull(afterClear.customColorPresets[0].design)
        assertFalse(afterClear.customColorPresets[2].isEmpty)
        assertEquals("Editorial Ivory", afterClear.customColorPresets[2].displayTitle)
    }

    @Test
    fun autoSaveOnChangePreferencePersistsAndDebouncesRapidDataStoreWrites() = runBlocking {
        prefsRepo.resetToCleanProductionDefaults(preserveBackupEmail = true)
        val initial = prefsRepo.getSettingsOnce()
        assertTrue("Auto-save on change should default to ON", initial.autoSaveOnChange)
        assertEquals(800L, initial.autoSaveDebounceMs)

        // 1. Toggle preference OFF and adjust debounce delay, verify persistence in DataStore
        prefsRepo.updateAutoSaveOnChange(enabled = false, debounceMs = 1500L)
        val updatedOff = prefsRepo.getSettingsOnce()
        assertFalse(updatedOff.autoSaveOnChange)
        assertEquals(1500L, updatedOff.autoSaveDebounceMs)

        // 2. Toggle back ON with 2500ms battery-saving delay
        prefsRepo.updateAutoSaveOnChange(enabled = true, debounceMs = 2500L)
        val updatedOn = prefsRepo.getSettingsOnce()
        assertTrue(updatedOn.autoSaveOnChange)
        assertEquals(2500L, updatedOn.autoSaveDebounceMs)

        // 3. Verify DebouncedSettingsWriter coalesces a burst of 15 rapid color edits into 1 single DataStore write
        var diskWriteCount = 0
        val writer = DebouncedSettingsWriter<DesignCustomization>(
            scope = this,
            onFlush = { design ->
                diskWriteCount += 1
                prefsRepo.updateDesignCustomization(design)
            }
        )

        val rapidHexes = listOf(
            "#111111", "#222222", "#333333", "#444444", "#555555",
            "#666666", "#777777", "#888888", "#999999", "#AAAAAA",
            "#BBBBBB", "#CCCCCC", "#DDDDDD", "#EEEEEE", "#1E40AF"
        )
        rapidHexes.forEach { hex ->
            writer.schedule(
                DesignCustomization(
                    primaryHex = hex,
                    fontOption = PlatformFontOption.LORA,
                    fontSizeSp = 11
                ),
                debounceMs = 150L
            )
            delay(15L)
        }
        assertTrue("Debounced write should still be pending immediately after burst", writer.isPending.value)
        assertEquals("Zero disk writes should fire mid-burst", 0, diskWriteCount)

        // Wait past debounce quiet window -> exactly 1 coalesced DataStore write occurs with the final value
        delay(260L)
        assertFalse(writer.isPending.value)
        assertEquals("15 rapid changes must coalesce into 1 single DataStore write", 1, diskWriteCount)
        assertEquals(15, writer.scheduledCount.value)
        assertEquals(1, writer.flushedCount.value)

        val persistedAfterDebounce = prefsRepo.getSettingsOnce()
        assertEquals("#1E40AF", persistedAfterDebounce.design.primaryHex)
        assertEquals(PlatformFontOption.LORA, persistedAfterDebounce.design.fontOption)

        // 4. Verify cancel() prevents writing discarded drafts
        writer.schedule(DesignCustomization(primaryHex = "#FF0000"), debounceMs = 150L)
        writer.cancel()
        delay(220L)
        assertEquals("Cancelled draft must not write to DataStore", 1, diskWriteCount)
        assertEquals("#1E40AF", prefsRepo.getSettingsOnce().design.primaryHex)
    }
}
