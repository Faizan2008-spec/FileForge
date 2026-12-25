package com.faizan.fileforge.core

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/**
 * Full ANSI SGR color & style parser supporting:
 * - Standard 16 colors (30–37, 40–47) & bright 16 colors (90–97, 100–107)
 * - 256-color palette (38;5;N, 48;5;N)
 * - 24-bit TrueColor RGB (38;2;R;G;B, 48;2;R;G;B)
 * - Bold, dim, italic, underline, strikethrough, reverse video, reset
 */
object AnsiColorParser {

    private val CSI_SGR = Regex("""\u001B\[([0-9;]*)m""")
    private val OTHER_ESC = Regex("""\u001B(?:\][^\u0007\u001B]*(?:\u0007|\u001B\\)|\[[0-9;?]*[ -/]*[@-~])""")

    private val STANDARD_16 = arrayOf(
        Color(0xFF1E222A), // 0 Black
        Color(0xFFE06C75), // 1 Red
        Color(0xFF98C379), // 2 Green
        Color(0xFFE5C07B), // 3 Yellow
        Color(0xFF61AFEF), // 4 Blue
        Color(0xFFC678DD), // 5 Magenta
        Color(0xFF56B6C2), // 6 Cyan
        Color(0xFFABB2BF), // 7 White
        Color(0xFF5C6370), // 8 Bright Black (Gray)
        Color(0xFFFF7B85), // 9 Bright Red
        Color(0xFFB5E890), // 10 Bright Green
        Color(0xFFFFD68A), // 11 Bright Yellow
        Color(0xFF7EC8FF), // 12 Bright Blue
        Color(0xFFE092F5), // 13 Bright Magenta
        Color(0xFF6FDCE8), // 14 Bright Cyan
        Color(0xFFFFFFFF)  // 15 Bright White
    )

    private fun color256(code: Int): Color {
        val idx = code.coerceIn(0, 255)
        if (idx < 16) return STANDARD_16[idx]
        if (idx in 16..231) {
            val c = idx - 16
            val r = (c / 36) % 6
            val g = (c / 6) % 6
            val b = c % 6
            val levels = intArrayOf(0, 95, 135, 175, 215, 255)
            return Color(levels[r], levels[g], levels[b])
        }
        val gray = 8 + (idx - 232) * 10
        return Color(gray, gray, gray)
    }

    fun parse(raw: String, defaultColor: Color = Color(0xFFE2E8F0)): AnnotatedString {
        if (!raw.contains('\u001B')) {
            return AnnotatedString(raw, SpanStyle(color = defaultColor))
        }

        // Remove non-SGR escape codes (cursor movement, titles, etc.)
        val cleaned = OTHER_ESC.replace(raw) { m ->
            if (m.value.endsWith("m")) m.value else ""
        }

        var fg: Color? = defaultColor
        var bg: Color? = null
        var bold = false
        var dim = false
        var italic = false
        var underline = false
        var strike = false
        var inverse = false

        fun currentStyle(): SpanStyle {
            val actualFg = if (inverse) (bg ?: Color(0xFF0F1115)) else (fg ?: defaultColor)
            val actualBg = if (inverse) (fg ?: defaultColor) else (bg ?: Color.Unspecified)
            val effFg = if (dim) actualFg.copy(alpha = 0.62f) else actualFg
            val deco = when {
                underline && strike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                underline -> TextDecoration.Underline
                strike -> TextDecoration.LineThrough
                else -> TextDecoration.None
            }
            return SpanStyle(
                color = effFg,
                background = actualBg,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                textDecoration = deco
            )
        }

        return buildAnnotatedString {
            var last = 0
            for (m in CSI_SGR.findAll(cleaned)) {
                if (m.range.first > last) {
                    val seg = cleaned.substring(last, m.range.first)
                    val start = length
                    append(seg)
                    addStyle(currentStyle(), start, length)
                }
                val paramsStr = m.groupValues[1]
                val codes = if (paramsStr.isEmpty()) listOf(0)
                else paramsStr.split(';').mapNotNull { it.toIntOrNull() }

                var i = 0
                while (i < codes.size) {
                    when (val c = codes[i]) {
                        0 -> {
                            fg = defaultColor; bg = null
                            bold = false; dim = false; italic = false
                            underline = false; strike = false; inverse = false
                        }
                        1 -> bold = true
                        2 -> dim = true
                        3 -> italic = true
                        4 -> underline = true
                        7 -> inverse = true
                        9 -> strike = true
                        22 -> { bold = false; dim = false }
                        23 -> italic = false
                        24 -> underline = false
                        27 -> inverse = false
                        29 -> strike = false
                        in 30..37 -> fg = STANDARD_16[c - 30]
                        39 -> fg = defaultColor
                        in 40..47 -> bg = STANDARD_16[c - 40]
                        49 -> bg = null
                        in 90..97 -> fg = STANDARD_16[c - 90 + 8]
                        in 100..107 -> bg = STANDARD_16[c - 100 + 8]
                        38 -> {
                            val mode = codes.getOrNull(i + 1)
                            if (mode == 5 && i + 2 < codes.size) {
                                fg = color256(codes[i + 2]); i += 2
                            } else if (mode == 2 && i + 4 < codes.size) {
                                fg = Color(
                                    codes[i + 2].coerceIn(0, 255),
                                    codes[i + 3].coerceIn(0, 255),
                                    codes[i + 4].coerceIn(0, 255)
                                )
                                i += 4
                            }
                        }
                        48 -> {
                            val mode = codes.getOrNull(i + 1)
                            if (mode == 5 && i + 2 < codes.size) {
                                bg = color256(codes[i + 2]); i += 2
                            } else if (mode == 2 && i + 4 < codes.size) {
                                bg = Color(
                                    codes[i + 2].coerceIn(0, 255),
                                    codes[i + 3].coerceIn(0, 255),
                                    codes[i + 4].coerceIn(0, 255)
                                )
                                i += 4
                            }
                        }
                    }
                    i++
                }
                last = m.range.last + 1
            }
            if (last < cleaned.length) {
                val seg = cleaned.substring(last)
                val start = length
                append(seg)
                addStyle(currentStyle(), start, length)
            }
        }
    }
}
