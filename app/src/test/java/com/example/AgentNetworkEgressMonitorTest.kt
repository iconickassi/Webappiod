package com.example

import com.example.engine.telemetry.AgentNetworkEgressMonitor
import com.example.engine.telemetry.EgressAlertSeverity
import com.example.engine.telemetry.EgressDestinationScope
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentNetworkEgressMonitorTest {

    @Before
    fun setUp() {
        AgentNetworkEgressMonitor.updateAirGapState(true)
        AgentNetworkEgressMonitor.setAlertThresholdBytes(256L * 1024L)
        AgentNetworkEgressMonitor.resetCounters()
    }

    @Test
    fun okHttpInterceptor_stripsAttributionHeaderAndMetersBytesPerAgent() {
        AgentNetworkEgressMonitor.updateAirGapState(false)
        var observedInternalHeader: String? = "NOT_INVOKED"

        val fakeNetworkInterceptor = Interceptor { chain ->
            val req = chain.request()
            observedInternalHeader = req.header(AgentNetworkEgressMonitor.INTERNAL_AGENT_HEADER)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("{\"ok\":true}".toResponseBody("application/json".toMediaType()))
                .build()
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(AgentNetworkEgressMonitor.createOkHttpInterceptor("Primary Operator"))
            .addInterceptor(fakeNetworkInterceptor)
            .build()

        // 1. Authorized loopback LLM request by Primary Operator
        val llmReq = Request.Builder()
            .url("http://127.0.0.1:11434/api/chat")
            .header(AgentNetworkEgressMonitor.INTERNAL_AGENT_HEADER, "Primary Operator")
            .post("{\"model\":\"qwen\",\"prompt\":\"hello\"}".toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(llmReq).execute().use { res ->
            assertEquals(200, res.code)
        }
        assertNull("Internal agent header must be stripped before hitting the wire", observedInternalHeader)

        // 2. Authorized external HTTPS request by Forge GitHub DevOps
        val ghReq = Request.Builder()
            .url("https://api.github.com/repos/owner/app")
            .header(AgentNetworkEgressMonitor.INTERNAL_AGENT_HEADER, "Forge GitHub DevOps")
            .post("{\"message\":\"sync\"}".toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(ghReq).execute().use { res ->
            assertEquals(200, res.code)
        }

        val snap = AgentNetworkEgressMonitor.snapshot.value
        assertEquals(2, snap.totalRequests)
        assertTrue(snap.totalOutgoingBytes > 0L)
        assertTrue(snap.totalExternalOutgoingBytes > 0L)
        assertEquals(0, snap.unexpectedEgressEvents)
        assertEquals(EgressAlertSeverity.MONITORED, snap.overallSeverity)

        val opProfile = snap.agents.first { it.agentId == "primary_operator" }
        val forgeProfile = snap.agents.first { it.agentId == "forge_github_devops" }
        assertTrue(opProfile.outgoingBytes > 0L)
        assertEquals(0L, opProfile.externalOutgoingBytes)
        assertTrue(forgeProfile.externalOutgoingBytes > 0L)
    }

    @Test
    fun airGapDefenseInDepth_blocksUnexpectedExternalEgressAtWire() {
        AgentNetworkEgressMonitor.updateAirGapState(true)

        val client = OkHttpClient.Builder()
            .addInterceptor(AgentNetworkEgressMonitor.createOkHttpInterceptor("Forge GitHub DevOps"))
            .build()

        val req = Request.Builder()
            .url("https://api.github.com/user")
            .get()
            .build()

        client.newCall(req).execute().use { res ->
            assertEquals(403, res.code)
        }

        val snap = AgentNetworkEgressMonitor.snapshot.value
        assertEquals(0L, snap.totalExternalOutgoingBytes)
        assertEquals(1, snap.totalBlockedAttempts)
        assertEquals(1, snap.unexpectedEgressEvents)
        assertEquals(EgressAlertSeverity.UNEXPECTED, snap.overallSeverity)
    }

    @Test
    fun spikeThresholdAndOsTrafficDrift_flagUnexpectedEgressAndResetCleanly() {
        AgentNetworkEgressMonitor.updateAirGapState(false)
        AgentNetworkEgressMonitor.setAlertThresholdBytes(64L * 1024L)

        // Exceed spike threshold with external bytes
        val evt = AgentNetworkEgressMonitor.recordOutgoingTraffic(
            agentName = "Backup & Trace Relay",
            method = "POST",
            host = "relay.example.com",
            endpointPreview = "relay.example.com/upload",
            scope = EgressDestinationScope.EXTERNAL_TLS,
            outgoingBytes = 80L * 1024L,
            incomingBytes = 512L,
            statusCode = 200,
            blocked = false,
            unexpected = false,
            reason = "Authorized backup upload"
        )
        assertTrue(evt.unexpected)
        assertEquals(EgressAlertSeverity.UNEXPECTED, AgentNetworkEgressMonitor.snapshot.value.overallSeverity)

        // Reset counters -> should return to ZERO-TRUST CLEAN
        AgentNetworkEgressMonitor.resetCounters()
        val clean = AgentNetworkEgressMonitor.snapshot.value
        assertEquals(0L, clean.totalOutgoingBytes)
        assertEquals(0, clean.unexpectedEgressEvents)
        assertEquals(EgressAlertSeverity.CLEAN, clean.overallSeverity)

        // Simulate unattributed OS TrafficStats drift while Air-Gap is ON
        AgentNetworkEgressMonitor.updateAirGapState(true)
        AgentNetworkEgressMonitor.pollOsTrafficStats(overrideUidTxBytes = 1000L)
        val drifted = AgentNetworkEgressMonitor.pollOsTrafficStats(overrideUidTxBytes = 1000L + 32L * 1024L)
        assertTrue(drifted.unaccountedOsTxBytes > 4096L)
        assertEquals(EgressAlertSeverity.UNEXPECTED, drifted.overallSeverity)

        // Verify byte formatter
        assertEquals("0 B", AgentNetworkEgressMonitor.formatBytes(0L))
        assertEquals("1.5 KB", AgentNetworkEgressMonitor.formatBytes(1536L))
        assertEquals("2.00 MB", AgentNetworkEgressMonitor.formatBytes(2L * 1024L * 1024L))
        assertFalse(AgentNetworkEgressMonitor.classifyScope("127.0.0.1", "http").isExternal)
        assertTrue(AgentNetworkEgressMonitor.classifyScope("api.github.com", "https").isExternal)
    }
}
