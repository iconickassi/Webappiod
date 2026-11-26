package com.example.engine.ide

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.ui.theme.SyntaxComment
import com.example.ui.theme.SyntaxFunction
import com.example.ui.theme.SyntaxKeyword
import com.example.ui.theme.SyntaxNumber
import com.example.ui.theme.SyntaxString
import com.example.ui.theme.SyntaxTag
import com.example.ui.theme.SyntaxType

class CodeSyntaxVisualTransformation(
    private val language: String
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = SyntaxHighlighter.highlight(text.text, language)
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

object SyntaxHighlighter {

    private val kotlinKeywords = setOf(
        "package", "import", "class", "interface", "object", "fun", "val", "var",
        "if", "else", "when", "for", "while", "do", "return", "true", "false", "null",
        "private", "public", "internal", "protected", "override", "suspend", "data",
        "sealed", "enum", "companion", "try", "catch", "finally", "throw", "in", "is", "as"
    )

    private val jsKeywords = setOf(
        "const", "let", "var", "function", "async", "await", "return", "if", "else",
        "for", "while", "switch", "case", "break", "continue", "class", "new", "try",
        "catch", "finally", "throw", "import", "export", "default", "true", "false",
        "null", "undefined", "typeof", "document", "window", "console"
    )

    private val pythonKeywords = setOf(
        "def", "class", "import", "from", "as", "return", "if", "elif", "else",
        "for", "while", "with", "try", "except", "finally", "raise", "pass", "break",
        "continue", "True", "False", "None", "and", "or", "not", "in", "is", "lambda", "async", "await"
    )

    private val cssKeywords = setOf(
        "root", "media", "keyframes", "display", "grid", "flex", "color", "background",
        "border", "padding", "margin", "font-family", "font-size", "font-weight",
        "border-radius", "position", "width", "height", "max-width", "gap", "cursor"
    )

    private val commentRegex = Regex("(//[^\\n]*|/\\*[\\s\\S]*?\\*/|<!--([\\s\\S]*?)-->)")
    private val pyCommentRegex = Regex("(#[^\\n]*)")
    private val stringRegex = Regex("(\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*'|`([^`\\\\]|\\\\.)*`)")
    private val numberRegex = Regex("\\b(0x[0-9a-fA-F]+|\\d+(\\.\\d+)?)\\b")
    private val htmlTagRegex = Regex("</?[a-zA-Z][a-zA-Z0-9-]*|/?\\s*>")
    private val jsonKeyRegex = Regex("\"([^\"\\\\]|\\\\.)*\"(?=\\s*:)")
    private val wordRegex = Regex("\\b[a-zA-Z_][a-zA-Z0-9_-]*\\b")
    private val callRegex = Regex("\\b([a-zA-Z_][a-zA-Z0-9_]*)(?=\\s*\\()")

    fun highlight(code: String, language: String): AnnotatedString {
        if (code.length > 24_000) {
            return AnnotatedString(code)
        }
        val lang = language.lowercase()
        val keywords = when (lang) {
            "kotlin" -> kotlinKeywords
            "javascript" -> jsKeywords
            "python" -> pythonKeywords
            "css" -> cssKeywords
            else -> emptySet()
        }

        return buildAnnotatedString {
            append(code)

            // 1. Keywords & Types
            if (keywords.isNotEmpty()) {
                wordRegex.findAll(code).forEach { match ->
                    val word = match.value
                    when {
                        word in keywords -> addStyle(
                            SpanStyle(color = SyntaxKeyword, fontWeight = FontWeight.Medium),
                            match.range.first,
                            match.range.last + 1
                        )
                        lang in setOf("kotlin", "javascript", "python") &&
                            word.first().isUpperCase() &&
                            word.any { it.isLowerCase() } -> addStyle(
                            SpanStyle(color = SyntaxType),
                            match.range.first,
                            match.range.last + 1
                        )
                    }
                }
            }

            // 2. Function calls
            if (lang in setOf("kotlin", "javascript", "python")) {
                callRegex.findAll(code).forEach { match ->
                    val name = match.groupValues[1]
                    if (name !in keywords) {
                        addStyle(
                            SpanStyle(color = SyntaxFunction),
                            match.range.first,
                            match.range.last + 1
                        )
                    }
                }
            }

            // 3. HTML/XML Tags
            if (lang == "html" || lang == "xml") {
                htmlTagRegex.findAll(code).forEach { match ->
                    addStyle(
                        SpanStyle(color = SyntaxTag, fontWeight = FontWeight.Medium),
                        match.range.first,
                        match.range.last + 1
                    )
                }
            }

            // 4. Numbers
            numberRegex.findAll(code).forEach { match ->
                addStyle(
                    SpanStyle(color = SyntaxNumber),
                    match.range.first,
                    match.range.last + 1
                )
            }

            // 5. Strings & JSON Keys
            stringRegex.findAll(code).forEach { match ->
                addStyle(
                    SpanStyle(color = SyntaxString),
                    match.range.first,
                    match.range.last + 1
                )
            }
            if (lang == "json") {
                jsonKeyRegex.findAll(code).forEach { match ->
                    addStyle(
                        SpanStyle(color = SyntaxType, fontWeight = FontWeight.Medium),
                        match.range.first,
                        match.range.last + 1
                    )
                }
            }

            // 6. Markdown headings
            if (lang == "markdown") {
                Regex("(?m)^#{1,6}\\s+.*$").findAll(code).forEach { match ->
                    addStyle(
                        SpanStyle(color = Color(0xFF10E89A), fontWeight = FontWeight.Bold),
                        match.range.first,
                        match.range.last + 1
                    )
                }
            }

            // 7. Comments (applied last to dominate)
            val cRegex = if (lang == "python" || lang == "shell") pyCommentRegex else commentRegex
            cRegex.findAll(code).forEach { match ->
                addStyle(
                    SpanStyle(color = SyntaxComment, fontStyle = FontStyle.Italic),
                    match.range.first,
                    match.range.last + 1
                )
            }
        }
    }
}
