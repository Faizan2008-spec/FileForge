package com.faizan.fileforge.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faizan.fileforge.core.AnsiColorParser
import com.faizan.fileforge.core.PrivilegedManager
import com.faizan.fileforge.model.AccessMode
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.AccentEmerald
import com.faizan.fileforge.ui.theme.AccentRose
import com.faizan.fileforge.ui.theme.SlateCard
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
private data class TermLine(val text: AnnotatedString, val plain: String)

private val TERM_BG = Color(0xFF0F1115)
private val TERM_FG = Color(0xFFE2E8F0)

@Composable
fun TerminalScreen(
    initialCwd: String,
    autoRunCommand: Triple<String, AccessMode, Int>? = null,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var mode by remember { mutableStateOf(AccessMode.LOCAL) }
    var cwd by remember(initialCwd) { mutableStateOf(initialCwd) }
    var cmd by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    val lines = remember {
        mutableStateListOf(
            TermLine(
                AnsiColorParser.parse(
                    "\u001B[1;36mFileForge Shell\u001B[0m — \u001B[32m16\u001B[0m/\u001B[38;5;214m256\u001B[0m/\u001B[38;2;255;105;180mTrueColor\u001B[0m ANSI enabled. Switch: Local / Root / Shizuku.",
                    TERM_FG
                ),
                "FileForge Shell — 16/256/TrueColor ANSI enabled. Switch: Local / Root / Shizuku."
            )
        )
    }
    val history = remember { mutableStateListOf<String>() }
    var histIdx by remember { mutableIntStateOf(-1) }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
    }

    fun appendPlain(msg: String, color: Color = TERM_FG) {
        lines.add(TermLine(AnnotatedString(msg, SpanStyle(color = color)), msg))
    }

    fun runCmd(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return
        history.add(0, trimmed)
        histIdx = -1
        cmd = ""

        if (trimmed == "clear") {
            lines.clear()
            return
        }

        val prompt = when (mode) {
            AccessMode.ROOT -> "#"
            AccessMode.SHIZUKU -> "S$"
            AccessMode.LOCAL -> "$"
        }
        appendPlain("[$cwd] $prompt $trimmed", AccentEmerald)

        if (trimmed.startsWith("cd ")) {
            val target = trimmed.removePrefix("cd ").trim().trim('"', '\'')
            val next = if (target.startsWith("/")) File(target) else File(cwd, target)
            cwd = runCatching { next.canonicalPath }.getOrDefault(target)
            appendPlain("cwd → $cwd", AccentCyan)
            return
        }

        scope.launch {
            running = true
            val parsedLines = withContext(Dispatchers.IO) {
                val rawOut = runCatching {
                    when (mode) {
                        AccessMode.LOCAL -> {
                            val dir = File(cwd).takeIf { it.isDirectory } ?: File("/")
                            val binDir = File(context.filesDir, "usr/bin").apply { mkdirs() }.absolutePath
                            val pb = ProcessBuilder("sh", "-c", trimmed)
                                .directory(dir)
                                .redirectErrorStream(true)
                            pb.environment().apply {
                                val oldPath = get("PATH") ?: "/system/bin:/system/xbin"
                                put("PATH", "$binDir:$oldPath")
                                put("TERM", "xterm-256color")
                                put("COLORTERM", "truecolor")
                                put("CLICOLOR", "1")
                                put("CLICOLOR_FORCE", "1")
                                put("FORCE_COLOR", "1")
                            }
                            val p = pb.start()
                            val text = p.inputStream.bufferedReader().readText()
                            val code = p.waitFor()
                            if (code == 0) text else "$text\n[exit $code]"
                        }
                        AccessMode.ROOT -> {
                            val qCwd = "'" + cwd.replace("'", "'\\''") + "'"
                            val binDir = File(context.filesDir, "usr/bin").apply { mkdirs() }.absolutePath
                            val env = "PATH=\"$binDir:\$PATH\" TERM=xterm-256color COLORTERM=truecolor CLICOLOR_FORCE=1 FORCE_COLOR=1"
                            val res = Shell.cmd("cd $qCwd 2>/dev/null; $env sh -c '${trimmed.replace("'", "'\\''")}'").exec()
                            val out = (res.out + res.err).joinToString("\n")
                            if (res.isSuccess) out else "$out\n[exit ${res.code}]"
                        }
                        AccessMode.SHIZUKU -> {
                            val svc = PrivilegedManager.shizukuService
                                ?: return@runCatching "ERR: Shizuku service not connected"
                            val env = "TERM=xterm-256color COLORTERM=truecolor CLICOLOR_FORCE=1 FORCE_COLOR=1"
                            svc.execCommand("$env $trimmed", cwd)
                        }
                    }
                }.getOrElse { "ERR: ${it.message}" }

                if (rawOut.isBlank()) emptyList()
                else rawOut.lines().take(600).map { line ->
                    val defaultCol = if (line.startsWith("ERR:") || line.startsWith("[exit ")) AccentRose else TERM_FG
                    val styled = AnsiColorParser.parse(line, defaultCol)
                    TermLine(styled, styled.text)
                }
            }
            lines.addAll(parsedLines)
            while (lines.size > 1500) lines.removeAt(0)
            running = false
        }
    }

    var lastAutoSeq by remember { mutableIntStateOf(-1) }
    LaunchedEffect(autoRunCommand) {
        val req = autoRunCommand ?: return@LaunchedEffect
        if (req.third != lastAutoSeq) {
            lastAutoSeq = req.third
            mode = req.second
            cwd = initialCwd
            runCmd(req.first)
        }
    }

    Column(Modifier.fillMaxSize().background(TERM_BG)) {
        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AccessMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = {
                            if (m == AccessMode.SHIZUKU && PrivilegedManager.shizukuService == null) {
                                PrivilegedManager.requestShizukuPermission()
                            }
                            mode = m
                        },
                        label = { Text(m.label) }
                    )
                }
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("shell", lines.joinToString("\n") { it.plain }))
                    onToast("Copied output")
                }) { Icon(Icons.Outlined.ContentCopy, "Copy") }
                IconButton(onClick = { lines.clear() }) {
                    Icon(Icons.Outlined.DeleteSweep, "Clear")
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            items(lines, contentType = { "term_line" }) { l ->
                Text(
                    text = l.text,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }

        // Quick command chips (with color flags + color test!)
        Row(
            Modifier
                .fillMaxWidth()
                .background(SlateCard)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val quickCmds = listOf(
                "ls -la --color=always" to "ls -la",
                "pwd" to "pwd",
                "id" to "id",
                "uname -a" to "uname -a",
                "df -h" to "df -h",
                "printf '\\033[1;31mRed \\033[32mGreen \\033[33mYellow \\033[34mBlue \\033[35mMag \\033[36mCyan \\033[38;5;208m256 \\033[38;2;255;100;200mRGB\\033[0m\\n'" to "color-test",
                "clear" to "clear"
            )
            quickCmds.forEach { (exec, label) ->
                FilterChip(selected = false, onClick = { runCmd(exec) }, label = { Text(label, fontSize = 11.sp) })
            }
            if (history.isNotEmpty()) {
                FilterChip(
                    selected = false,
                    onClick = {
                        histIdx = (histIdx + 1).coerceAtMost(history.lastIndex)
                        cmd = history[histIdx]
                    },
                    label = { Text("↑ Prev", fontSize = 11.sp) }
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = cmd,
                onValueChange = { cmd = it },
                placeholder = { Text(if (running) "Running…" else "Enter command…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { runCmd(cmd) }),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            IconButton(enabled = !running, onClick = { runCmd(cmd) }) {
                Icon(Icons.AutoMirrored.Outlined.Send, "Run", tint = AccentCyan)
            }
        }
    }
}
