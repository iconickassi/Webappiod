package com.example

import com.example.engine.ide.CodeDiagnosticsEngine
import com.example.engine.ide.DiagnosticSeverity
import com.example.engine.security.ZeroTrustGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `path traversal and unsafe workspace paths are blocked`() {
        assertNull(ZeroTrustGuard.sanitizeRelativePath("../secrets.env"))
        assertNull(ZeroTrustGuard.sanitizeRelativePath("/etc/passwd"))
        assertNull(ZeroTrustGuard.sanitizeRelativePath("src\\..\\hack.kt"))
        assertEquals("src/Main.kt", ZeroTrustGuard.sanitizeRelativePath("src/Main.kt"))
    }

    @Test
    fun `air-gap and third-party cloud egress are hard blocked`() {
        val airGapRes = ZeroTrustGuard.validateEgressUrl(
            rawUrl = "http://127.0.0.1:11434/api/chat",
            airGapEnforced = true,
            allowLanLlm = false,
            hostAllowlistCsv = "127.0.0.1,localhost"
        )
        assertFalse(airGapRes.allowed)

        val externalRes = ZeroTrustGuard.validateEgressUrl(
            rawUrl = "https://api.openai.com/v1/chat/completions",
            airGapEnforced = false,
            allowLanLlm = true,
            hostAllowlistCsv = "127.0.0.1,192.168.1.50"
        )
        assertFalse(externalRes.allowed)

        val metadataRes = ZeroTrustGuard.validateEgressUrl(
            rawUrl = "http://169.254.169.254/latest/meta-data",
            airGapEnforced = false,
            allowLanLlm = true,
            hostAllowlistCsv = "169.254.169.254"
        )
        assertFalse(metadataRes.allowed)

        val localRes = ZeroTrustGuard.validateEgressUrl(
            rawUrl = "http://127.0.0.1:11434/api/chat",
            airGapEnforced = false,
            allowLanLlm = false,
            hostAllowlistCsv = "127.0.0.1,localhost"
        )
        assertTrue(localRes.allowed)
    }

    @Test
    fun `constant time token verification matches accurately`() {
        val token = ZeroTrustGuard.generateSessionToken()
        assertEquals(64, token.length)
        assertTrue(ZeroTrustGuard.verifyTokenConstantTime(token, token))
        val flippedLast = if (token.endsWith("0")) "1" else "0"
        assertFalse(ZeroTrustGuard.verifyTokenConstantTime(token.dropLast(1) + flippedLast, token))
        assertFalse(ZeroTrustGuard.verifyTokenConstantTime(null, token))
    }

    @Test
    fun `diagnostics catches unsafe sinks and unclosed braces`() {
        val code = """
            function demo() {
              document.body.innerHTML = "unsafe";
        """.trimIndent()
        val issues = CodeDiagnosticsEngine.analyzeFile("app.js", "javascript", code)
        assertTrue(issues.any { it.severity == DiagnosticSeverity.SECURITY && it.code == "ZT-XSS" })
        assertTrue(issues.any { it.severity == DiagnosticSeverity.ERROR && it.code == "SYN-UNCLOSED" })
    }
}
