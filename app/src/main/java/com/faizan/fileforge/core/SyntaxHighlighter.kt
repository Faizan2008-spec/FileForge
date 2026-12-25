package com.faizan.fileforge.core

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import java.util.Locale

object SyntaxHighlighter {
    private val ColorKeyword = Color(0xFF7DD3FC)
    private val ColorString = Color(0xFF86EFAC)
    private val ColorComment = Color(0xFF64748B)
    private val ColorNumber = Color(0xFFFBBF24)
    private val ColorTag = Color(0xFFF472B6)
    private val ColorAttr = Color(0xFFA5B4FC)
    private val ColorBase = Color(0xFFE2E8F0)

    private val COMMON_KEYWORDS = setOf(
        "fun", "val", "var", "class", "object", "interface", "enum", "package", "import",
        "return", "if", "else", "when", "for", "while", "do", "try", "catch", "finally",
        "throw", "public", "private", "protected", "internal", "override", "abstract",
        "static", "final", "void", "boolean", "int", "long", "float", "double", "string",
        "true", "false", "null", "new", "this", "super", "extends", "implements", "def",
        "elif", "from", "as", "async", "await", "const", "let", "function", "export",
        "method", "locals", "prologue", "registers", "invoke", "const-string", "return-void",
        "echo", "fi", "then", "done", "esac", "case", "exit", "select", "where", "insert", "update", "delete"
    )

    private val reString = Regex("""("(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*')""")
    private val reCommentSlash = Regex("""//.*$""", RegexOption.MULTILINE)
    private val reCommentBlock = Regex("""/\*[\s\S]*?\*/""")
    private val reCommentHash = Regex("""#.*$""", RegexOption.MULTILINE)
    private val reCommentXml = Regex("""<!--[\s\S]*?-->""")
    private val reNumber = Regex("""\b(?:0x[0-9a-fA-F]+|\d+(?:\.\d+)?)\b""")
    private val reWord = Regex("""\b[A-Za-z_][A-Za-z0-9_-]*\b""")
    private val reXmlTag = Regex("""</?[A-Za-z_:][A-Za-z0-9_.:-]*|/?>""")
    private val reXmlAttr = Regex("""\b[A-Za-z_:][A-Za-z0-9_.:-]*(?=\s*=)""")

    fun highlight(text: String, fileExtension: String): AnnotatedString {
        if (text.length > 120_000) return AnnotatedString(text, SpanStyle(color = ColorBase))
        val ext = fileExtension.lowercase(Locale.ROOT)
        return buildAnnotatedString {
            append(text)
            addStyle(SpanStyle(color = ColorBase), 0, text.length)

            if (ext in setOf("xml", "html", "htm", "svg")) {
                reXmlAttr.findAll(text).forEach {
                    addStyle(SpanStyle(color = ColorAttr), it.range.first, it.range.last + 1)
                }
                reXmlTag.findAll(text).forEach {
                    addStyle(SpanStyle(color = ColorTag, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
                }
                reString.findAll(text).forEach {
                    addStyle(SpanStyle(color = ColorString), it.range.first, it.range.last + 1)
                }
                reCommentXml.findAll(text).forEach {
                    addStyle(SpanStyle(color = ColorComment), it.range.first, it.range.last + 1)
                }
                return@buildAnnotatedString
            }

            reWord.findAll(text).forEach { m ->
                if (m.value.lowercase(Locale.ROOT) in COMMON_KEYWORDS) {
                    addStyle(SpanStyle(color = ColorKeyword, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
                }
            }
            reNumber.findAll(text).forEach {
                addStyle(SpanStyle(color = ColorNumber), it.range.first, it.range.last + 1)
            }
            reString.findAll(text).forEach {
                addStyle(SpanStyle(color = ColorString), it.range.first, it.range.last + 1)
            }
            if (ext in setOf("sh", "bash", "zsh", "py", "yaml", "yml", "prop", "properties", "ini", "toml", "smali")) {
                reCommentHash.findAll(text).forEach {
                    addStyle(SpanStyle(color = ColorComment), it.range.first, it.range.last + 1)
                }
            } else {
                reCommentSlash.findAll(text).forEach {
                    addStyle(SpanStyle(color = ColorComment), it.range.first, it.range.last + 1)
                }
                reCommentBlock.findAll(text).forEach {
                    addStyle(SpanStyle(color = ColorComment), it.range.first, it.range.last + 1)
                }
            }
        }
    }
}
