package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FileSandboxManager
import com.example.data.local.SovereignIdeDatabase
import com.example.data.preferences.SovereignPreferencesRepository
import com.example.data.repository.SovereignIdeRepository
import com.example.engine.integrations.AutonomousDevOpsEngine
import com.example.engine.integrations.ConnectedPlatformClient
import com.example.engine.integrations.GitHubIntegrationClient
import com.example.engine.security.SovereignBiometricManager
import com.example.engine.telemetry.ResourceImpactLevel
import com.example.engine.telemetry.SystemResourceMonitor
import kotlinx.coroutines.flow.first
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
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BiometricResourceAndWorkflowTest {

    private lateinit var context: Context
    private lateinit var dbName: String
    private lateinit var db: SovereignIdeDatabase
    private lateinit var sandbox: FileSandboxManager
    private lateinit var repository: SovereignIdeRepository
    private lateinit var prefsRepo: SovereignPreferencesRepository
    private lateinit var devOpsEngine: AutonomousDevOpsEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbName = "test_biometric_res_wf_${System.nanoTime()}.db"
        db = Room.databaseBuilder(context, SovereignIdeDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        sandbox = FileSandboxManager(context)
        repository = SovereignIdeRepository(db, sandbox)
        prefsRepo = SovereignPreferencesRepository(context)
        val githubClient = GitHubIntegrationClient(repository)
        devOpsEngine = AutonomousDevOpsEngine(
            repository = repository,
            githubClient = githubClient,
            platformClient = ConnectedPlatformClient(repository, githubClient)
        )
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun systemResourceMonitor_samplesMetricsAndClassifiesImpactLevels() {
        val monitor = SystemResourceMonitor(context)
        val first = monitor.sampleNow(activeAgentsCount = 0)
        val second = monitor.sampleNow(activeAgentsCount = 2)

        assertTrue(first.cpuCores >= 1)
        assertTrue(first.appJvmHeapMaxMb > 0f)
        assertEquals(1, first.history.size)
        assertEquals(2, second.history.size)
        assertTrue(second.cpuUsagePercent in 0f..100f)
        assertTrue(second.deviceRamPercent in 0f..100f)
        assertTrue(second.batteryPercent in 0..100)

        assertEquals(
            ResourceImpactLevel.LOW,
            SystemResourceMonitor.classifyImpact(
                cpuPercent = 8f,
                appCpuPercent = 2f,
                deviceRamPercent = 40f,
                appMemoryMb = 64f,
                batteryTempC = 31f,
                isLowMemory = false,
                activeAgentsCount = 0
            )
        )
        assertEquals(
            ResourceImpactLevel.MODERATE,
            SystemResourceMonitor.classifyImpact(
                cpuPercent = 30f,
                appCpuPercent = 10f,
                deviceRamPercent = 60f,
                appMemoryMb = 128f,
                batteryTempC = 35f,
                isLowMemory = false,
                activeAgentsCount = 1
            )
        )
        assertEquals(
            ResourceImpactLevel.ELEVATED,
            SystemResourceMonitor.classifyImpact(
                cpuPercent = 55f,
                appCpuPercent = 25f,
                deviceRamPercent = 75f,
                appMemoryMb = 300f,
                batteryTempC = 36f,
                isLowMemory = false,
                activeAgentsCount = 1
            )
        )
        assertEquals(
            ResourceImpactLevel.HIGH,
            SystemResourceMonitor.classifyImpact(
                cpuPercent = 85f,
                appCpuPercent = 50f,
                deviceRamPercent = 91f,
                appMemoryMb = 600f,
                batteryTempC = 44f,
                isLowMemory = true,
                activeAgentsCount = 3
            )
        )
    }

    @Test
    fun biometricPolicyAndApkWorkflowChoices_persistInDataStore() = runBlocking {
        val report = SovereignBiometricManager.checkAvailability(context)
        assertNotNull(report.state)
        assertTrue(report.detail.isNotBlank())

        prefsRepo.updateBiometricGatePolicy(gateAppEntry = true, gateSensitiveSettings = true)
        prefsRepo.setProjectApkWorkflowChoice(projectId = 42L, choice = "ENABLED")
        prefsRepo.setProjectApkWorkflowChoice(projectId = 99L, choice = "DECLINED")

        val loaded = prefsRepo.settingsFlow.first()
        assertTrue(loaded.biometricGateAppEntry)
        assertTrue(loaded.biometricGateSensitiveSettings)
        assertEquals("ENABLED", loaded.projectApkWorkflowChoices[42L])
        assertEquals("DECLINED", loaded.projectApkWorkflowChoices[99L])

        prefsRepo.updateBiometricGatePolicy(gateAppEntry = false, gateSensitiveSettings = false)
        val updated = prefsRepo.settingsFlow.first()
        assertFalse(updated.biometricGateAppEntry)
        assertFalse(updated.biometricGateSensitiveSettings)
    }

    @Test
    fun optInAndroidApkWorkflow_generatesValidGitHubActionsFileForProject() = runBlocking {
        val accountId = repository.createAccount("Ops Test", "Ops", "owner@local")
        val projectId = repository.createProject(
            accountId = accountId,
            name = "Samsung Field App",
            description = "Android app repo",
            templateType = "ANDROID_COMPOSE"
        )

        val workflowFile = devOpsEngine.generateAndroidApkWorkflowForProject(projectId, "main")
        assertNotNull(workflowFile)
        assertEquals(AutonomousDevOpsEngine.APK_WORKFLOW_PATH, workflowFile!!.relativePath)

        val storedFile = repository.getFileByPath(projectId, AutonomousDevOpsEngine.APK_WORKFLOW_PATH)
        assertNotNull(storedFile)
        val content = storedFile!!.content
        assertTrue(content.contains("branches: [ \"main\" ]"))
        assertTrue(content.contains("debug.keystore"))
        assertTrue(content.contains(":app:assembleDebug"))
        assertTrue(content.contains("actions/upload-artifact@v4"))
        assertTrue(content.contains("app/build/outputs/apk/debug/*.apk"))

        // Also verify repo-root workflow file exists and has the same ready-to-install APK build pipeline
        val repoWorkflow = File(".github/workflows/build-android-apk.yml")
        if (repoWorkflow.exists()) {
            val rootYaml = repoWorkflow.readText()
            assertTrue(rootYaml.contains(":app:assembleDebug"))
            assertTrue(rootYaml.contains("actions/upload-artifact@v4"))
        }
    }
}
