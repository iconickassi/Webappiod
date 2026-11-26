package com.example.engine.ide

import org.json.JSONArray
import org.json.JSONObject

enum class DiagnosticSeverity { ERROR, WARNING, SECURITY, INFO }

data class CodeDiagnostic(
    val filePath: String,
    val line: Int,
    val severity: DiagnosticSeverity,
    val code: String,
    val message: String
)

object CodeDiagnosticsEngine {

    private val secretPatterns = listOf(
        Regex("""AIza[0-9A-Za-z\-_]{20,}""") to "Potential hardcoded API key detected",
        Regex("""sk-[0-9A-Za-z]{20,}""") to "Potential hardcoded secret token detected",
        Regex("""ghp_[0-9A-Za-z]{20,}""") to "Potential hardcoded personal access token detected",
        Regex("""(?i)(password|secret|api_key)\s*[:=]\s*["'][^"']{8,}["']""") to "Hardcoded credential literal found"
    )

    fun analyzeFile(path: String, language: String, content: String): List<CodeDiagnostic> {
        val issues = mutableListOf<CodeDiagnostic>()
        val lines = content.lines()

        // 1. Zero-Trust security hygiene checks
        lines.forEachIndexed { idx, line ->
            val lineNum = idx + 1
            secretPatterns.forEach { (regex, msg) ->
                if (regex.containsMatchIn(line)) {
                    issues.add(
                        CodeDiagnostic(path, lineNum, DiagnosticSeverity.SECURITY, "ZT-SECRET", msg)
                    )
                }
            }
            if (language in setOf("javascript", "html")) {
                if (line.contains("eval(") || line.contains("document.write(")) {
                    issues.add(
                        CodeDiagnostic(
                            path, lineNum, DiagnosticSeverity.SECURITY, "ZT-EVAL",
                            "Unsafe dynamic execution sink (eval / document.write) detected."
                        )
                    )
                }
                if (line.contains(".innerHTML")) {
                    issues.add(
                        CodeDiagnostic(
                            path, lineNum, DiagnosticSeverity.SECURITY, "ZT-XSS",
                            "Prefer textContent or DOM node creation over innerHTML."
                        )
                    )
                }
                if (Regex("""https?://(?!(127\.0\.0\.1|localhost))[^\s"'<>]+""").containsMatchIn(line)) {
                    issues.add(
                        CodeDiagnostic(
                            path, lineNum, DiagnosticSeverity.WARNING, "ZT-EGRESS",
                            "External network URL detected; verify air-gap compliance."
                        )
                    )
                }
            }
        }

        // 2. JSON strict syntax validation
        if (language == "json") {
            val trimmed = content.trim()
            if (trimmed.isNotEmpty()) {
                val jsonError = runCatching {
                    if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
                }.exceptionOrNull()
                if (jsonError != null) {
                    issues.add(
                        CodeDiagnostic(
                            path, 1, DiagnosticSeverity.ERROR, "JSON-PARSE",
                            jsonError.message ?: "Invalid JSON structure"
                        )
                    )
                }
            }
        }

        // 3. Brace / Parenthesis / Bracket balance check
        if (language in setOf("kotlin", "javascript", "css", "json")) {
            val stack = ArrayDeque<Pair<Char, Int>>()
            var inSingleQuote = false
            var inDoubleQuote = false
            lines.forEachIndexed { idx, line ->
                val lineNum = idx + 1
                var i = 0
                while (i < line.length) {
                    val ch = line[i]
                    if (!inSingleQuote && !inDoubleQuote && ch == '/' && i + 1 < line.length && line[i + 1] == '/') {
                        break // line comment
                    }
                    if (ch == '\\') {
                        i += 2
                        continue
                    }
                    if (ch == '"' && !inSingleQuote) inDoubleQuote = !inDoubleQuote
                    else if (ch == '\'' && !inDoubleQuote) inSingleQuote = !inSingleQuote
                    else if (!inSingleQuote && !inDoubleQuote) {
                        when (ch) {
                            '{', '(', '[' -> stack.addLast(ch to lineNum)
                            '}', ')', ']' -> {
                                val expected = when (ch) {
                                    '}' -> '{'
                                    ')' -> '('
                                    else -> '['
                                }
                                if (stack.isEmpty() || stack.last().first != expected) {
                                    issues.add(
                                        CodeDiagnostic(
                                            path, lineNum, DiagnosticSeverity.ERROR, "SYN-DELIM",
                                            "Unmatched closing '$ch'"
                                        )
                                    )
                                } else {
                                    stack.removeLast()
                                }
                            }
                        }
                    }
                    i++
                }
            }
            if (stack.isNotEmpty()) {
                val (openChar, openLine) = stack.last()
                issues.add(
                    CodeDiagnostic(
                        path, openLine, DiagnosticSeverity.ERROR, "SYN-UNCLOSED",
                        "Unclosed '$openChar' opened on line $openLine"
                    )
                )
            }
        }

        // 4. HTML CSP zero-trust recommendation
        if (language == "html" && !content.contains("Content-Security-Policy", ignoreCase = true)) {
            issues.add(
                CodeDiagnostic(
                    path, 1, DiagnosticSeverity.INFO, "ZT-CSP",
                    "Consider adding a strict Content-Security-Policy meta header."
                )
            )
        }

        return issues
    }

    fun formatCode(language: String, content: String): String {
        if (language == "json") {
            val trimmed = content.trim()
            return runCatching {
                if (trimmed.startsWith("[")) JSONArray(trimmed).toString(2)
                else JSONObject(trimmed).toString(2)
            }.getOrDefault(content)
        }

        if (language in setOf("kotlin", "javascript", "css")) {
            val out = StringBuilder()
            var indent = 0
            val indentUnit = "  "
            content.lines().forEach { rawLine ->
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty()) {
                    out.append('\n')
                    return@forEach
                }
                if (trimmed.startsWith("}") || trimmed.startsWith("]") || trimmed.startsWith(")")) {
                    indent = (indent - 1).coerceAtLeast(0)
                }
                out.append(indentUnit.repeat(indent)).append(trimmed).append('\n')
                val opens = trimmed.count { it == '{' }
                val closes = trimmed.count { it == '}' }
                val delta = opens - closes
                if (delta > 0) indent += delta
                else if (delta < 0 && !trimmed.startsWith("}")) {
                    indent = (indent + delta).coerceAtLeast(0)
                }
            }
            return out.toString().trimEnd() + "\n"
        }

        // Trim trailing whitespace cleanly for other languages
        return content.lines().joinToString("\n") { it.trimEnd() }.trimEnd() + "\n"
    }
}
