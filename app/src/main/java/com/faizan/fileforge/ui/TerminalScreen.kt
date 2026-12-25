package com.faizan.fileforge.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faizan.fileforge.core.AnsiColorParser
import com.faizan.fileforge.core.PrivilegedManager
import com.faizan.fileforge.model.AccessMode
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.AccentEmerald
import com.faizan.fileforge.ui.theme.AccentRose
import com.faizan.fileforge.ui.theme.DarkDivider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

@Immutable
private data class TermLine(val text: AnnotatedString, val plain: String)

private val TERM_BG = Color(0xFF0A0C10)
private val TERM_BAR = Color(0xFF161920)
private val TERM_KEY_BG = Color(0xFF232732)
private val TERM_FG = Color(0xFFE5E9F0)

@Composable
fun TerminalScreen(
    initialCwd: String,
    autoRunCommand: Triple<String, AccessMode, Int>? = null,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var mode by remember { mutableStateOf(autoRunCommand?.second ?: AccessMode.LOCAL) }
    var cwd by remember(initialCwd) { mutableStateOf(initialCwd) }
    var cmd by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var fontSizeSp by remember { mutableFloatStateOf(12f) }

    var activeProc by remember { mutableStateOf<Process?>(null) }
    var activeStdin by remember { mutableStateOf<OutputStream?>(null) }
    var readerJob by remember { mutableStateOf<Job?>(null) }

    val lines = remember {
        mutableStateListOf(
            TermLine(
                AnsiColorParser.parse(
                    "\u001B[1;36mFileForge Terminal\u001B[0m • \u001B[32m16\u001B[0m/\u001B[38;5;214m256\u001B[0m/\u001B[38;2;255;105;180mTrueColor\u001B[0m • Live Interactive Stdin",
                    TERM_FG
                ),
                "FileForge Terminal • 16/256/TrueColor • Live Interactive Stdin"
            )
        )
    }
    val history = remember { mutableStateListOf<String>() }
    var histIdx by remember { mutableIntStateOf(-1) }

    fun appendLine(raw: String, defaultColor: Color = TERM_FG, replaceLast: Boolean = false) {
        val parsed = AnsiColorParser.parse(raw, defaultColor)
        val entry = TermLine(parsed, parsed.text)
        if (replaceLast && lines.isNotEmpty()) {
            lines[lines.lastIndex] = entry
        } else {
            lines.add(entry)
            if (lines.size > 2000) lines.removeAt(0)
        }
    }

    fun killRunning() {
        runCatching { activeStdin?.close() }
        runCatching { activeProc?.destroyForcibly() }
        readerJob?.cancel()
        activeProc = null
        activeStdin = null
        if (running) {
            running = false
            appendLine("^C [terminated]", AccentRose)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeStdin?.close() }
            runCatching { activeProc?.destroy() }
            readerJob?.cancel()
        }
    }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.scrollToItem(lines.lastIndex)
    }

    fun sendToActiveProcess(text: String) {
        val os = activeStdin ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                os.write((text + "\n").toByteArray(Charsets.UTF_8))
                os.flush()
            }
        }
        appendLine("> $text", AccentCyan)
    }

    fun runCmd(input: String, overrideMode: AccessMode? = null) {
        val trimmed = input.trim()
        if (trimmed.isEmpty() && !running) return

        // If a live process is running, route input straight into its STDIN!
        if (running && activeStdin != null) {
            cmd = ""
            sendToActiveProcess(input)
            return
        }

        val runMode = overrideMode ?: mode
        mode = runMode
        if (trimmed.isNotEmpty()) {
            history.add(0, trimmed)
            if (history.size > 100) history.removeAt(history.lastIndex)
            histIdx = -1
        }
        cmd = ""

        if (trimmed == "clear") {
            lines.clear()
            return
        }

        val promptChar = when (runMode) {
            AccessMode.ROOT -> "#"
            AccessMode.SHIZUKU -> "S$"
            AccessMode.LOCAL -> "$"
        }
        appendLine("[$cwd] $promptChar $trimmed", AccentEmerald)

        if (trimmed.startsWith("cd ")) {
            val target = trimmed.removePrefix("cd ").trim().trim('"', '\'')
            val next = if (target.startsWith("/")) File(target) else File(cwd, target)
            cwd = runCatching { next.canonicalPath }.getOrDefault(target)
            appendLine("cwd → $cwd", AccentCyan)
            return
        }

        val binDir = File(context.filesDir, "usr/bin").apply { mkdirs() }.absolutePath
        val qCwd = "'" + cwd.replace("'", "'\\''") + "'"
        val envPrefix = "export PATH=\"$binDir:\$PATH\" TERM=xterm-256color COLORTERM=truecolor CLICOLOR=1 CLICOLOR_FORCE=1 FORCE_COLOR=1"

        if (runMode == AccessMode.SHIZUKU) {
            running = true
            readerJob = scope.launch {
                val out = withContext(Dispatchers.IO) {
                    val svc = PrivilegedManager.shizukuService
                        ?: return@withContext "ERR: Shizuku service not connected"
                    runCatching { svc.execCommand("$envPrefix; $trimmed 2>&1", cwd) }
                        .getOrElse { "ERR: ${it.message}" }
                }
                if (out.isNotBlank()) {
                    out.lines().forEach { l ->
                        val col = if (l.startsWith("ERR:") || l.startsWith("[exit ")) AccentRose else TERM_FG
                        appendLine(l, col)
                    }
                }
                running = false
            }
            return
        }

        // TRUE live streaming process with merged stdout+stderr & interactive stdin!
        running = true
        readerJob = scope.launch(Dispatchers.IO) {
            try {
                val pb = if (runMode == AccessMode.ROOT) {
                    ProcessBuilder("su").redirectErrorStream(true)
                } else {
                    val workDir = File(cwd).takeIf { it.isDirectory } ?: File("/")
                    ProcessBuilder("sh").directory(workDir).redirectErrorStream(true)
                }
                pb.environment().apply {
                    val oldPath = get("PATH") ?: "/system/bin:/system/xbin:/sbin:/vendor/bin"
                    put("PATH", "$binDir:$oldPath")
                    put("TERM", "xterm-256color")
                    put("COLORTERM", "truecolor")
                    put("CLICOLOR", "1")
                    put("CLICOLOR_FORCE", "1")
                    put("FORCE_COLOR", "1")
                }

                val proc = pb.start()
                val stdin = proc.outputStream
                withContext(Dispatchers.Main) {
                    activeProc = proc
                    activeStdin = stdin
                }

                // Feed setup + command + exit marker (without closing stdin prematurely so interactive reads work!)
                val scriptBlock = buildString {
                    append("$envPrefix\n")
                    append("cd $qCwd 2>/dev/null\n")
                    append("$trimmed\n")
                    append("__ff_rc=\$?; echo \"[exit \$__ff_rc]\"\n")
                    append("exit \$__ff_rc\n")
                }
                stdin.write(scriptBlock.toByteArray(Charsets.UTF_8))
                stdin.flush()

                // Stream raw chunks so prompts WITHOUT trailing newlines appear immediately!
                val ins = proc.inputStream
                val buf = ByteArray(4096)
                val lineBuf = StringBuilder()
                var overwriteLast = false

                while (isActive) {
                    val n = ins.read(buf)
                    if (n <= 0) break
                    val chunk = String(buf, 0, n, Charsets.UTF_8)
                    for (ch in chunk) {
                        when (ch) {
                            '\r' -> {
                                // Carriage return for progress bars
                                if (lineBuf.isNotEmpty()) {
                                    val snapshot = lineBuf.toString()
                                    val rep = overwriteLast
                                    withContext(Dispatchers.Main) {
                                        appendLine(snapshot, TERM_FG, replaceLast = rep)
                                    }
                                    lineBuf.clear()
                                    overwriteLast = true
                                }
                            }
                            '\n' -> {
                                val snapshot = lineBuf.toString()
                                val rep = overwriteLast
                                val col = if (snapshot.startsWith("[exit ") && snapshot != "[exit 0]") AccentRose
                                else if (snapshot == "[exit 0]") AccentEmerald
                                else TERM_FG
                                withContext(Dispatchers.Main) {
                                    appendLine(snapshot, col, replaceLast = rep)
                                }
                                lineBuf.clear()
                                overwriteLast = false
                            }
                            else -> lineBuf.append(ch)
                        }
                    }
                    // Flush partial interactive prompt (e.g. "Select option: ") immediately!
                    if (lineBuf.isNotEmpty()) {
                        val snapshot = lineBuf.toString()
                        val rep = overwriteLast
                        withContext(Dispatchers.Main) {
                            appendLine(snapshot, TERM_FG, replaceLast = rep)
                        }
                        overwriteLast = true
                    }
                }
                proc.waitFor()
            } catch (e: Throwable) {
                if (isActive) {
                    withContext(Dispatchers.Main) {
                        appendLine("ERR: ${e.message ?: e::class.simpleName}", AccentRose)
                    }
                }
            } finally {
                withContext(Dispatchers.Main) {
                    activeProc = null
                    activeStdin = null
                    running = false
                }
            }
        }
    }

    var lastAutoSeq by remember { mutableIntStateOf(-1) }
    LaunchedEffect(autoRunCommand) {
        val req = autoRunCommand ?: return@LaunchedEffect
        if (req.third != lastAutoSeq) {
            lastAutoSeq = req.third
            cwd = initialCwd
            runCmd(req.first, overrideMode = req.second)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(TERM_BG)
            .imePadding()
            .navigationBarsPadding()
    ) {
        // Sleek compact top status & control bar
        Row(
            Modifier
                .fillMaxWidth()
                .background(TERM_BAR)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Mode pills
            AccessMode.entries.forEach { m ->
                val sel = mode == m
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) Color(0xFF1E3A5F) else TERM_KEY_BG)
                        .clickable {
                            if (m == AccessMode.SHIZUKU && PrivilegedManager.shizukuService == null) {
                                PrivilegedManager.requestShizukuPermission()
                            }
                            mode = m
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        m.label,
                        fontSize = 11.5.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (sel) AccentCyan else Color(0xFF9AA0A6)
                    )
                }
            }
            if (running) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(AccentEmerald)
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { fontSizeSp = (fontSizeSp - 1f).coerceAtLeast(9f) }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Outlined.TextDecrease, "Smaller", tint = Color(0xFFCBD5E1), modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = { fontSizeSp = (fontSizeSp + 1f).coerceAtMost(20f) }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Outlined.TextIncrease, "Larger", tint = Color(0xFFCBD5E1), modifier = Modifier.size(17.dp))
            }
            if (running) {
                IconButton(onClick = { killRunning() }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Outlined.StopCircle, "Stop", tint = AccentRose, modifier = Modifier.size(19.dp))
                }
            }
            IconButton(onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("terminal", lines.joinToString("\n") { it.plain }))
                onToast("Copied terminal output")
            }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Outlined.ContentCopy, "Copy", tint = Color(0xFFCBD5E1), modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = { lines.clear() }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Outlined.DeleteSweep, "Clear", tint = Color(0xFFCBD5E1), modifier = Modifier.size(18.dp))
            }
        }
        HorizontalDivider(color = DarkDivider, thickness = 0.5.dp)

        // Full-bleed ANSI terminal output buffer
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            itemsIndexed(lines, key = { idx, _ -> idx }, contentType = { _, _ -> "term_line" }) { _, l ->
                Text(
                    text = l.text,
                    fontFamily = FontFamily.Monospace,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.35f).sp
                )
            }
        }

        // Termux-style quick keys / command bar
        Row(
            Modifier
                .fillMaxWidth()
                .background(TERM_BAR)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (running) {
                TermKeyChip("CTRL+C", AccentRose) { killRunning() }
                TermKeyChip("Enter") { sendToActiveProcess("") }
                TermKeyChip("y") { sendToActiveProcess("y") }
                TermKeyChip("n") { sendToActiveProcess("n") }
                TermKeyChip("1") { sendToActiveProcess("1") }
                TermKeyChip("2") { sendToActiveProcess("2") }
                TermKeyChip("0") { sendToActiveProcess("0") }
            } else {
                TermKeyChip("ls -la") { runCmd("ls -la --color=always") }
                TermKeyChip("id") { runCmd("id") }
                TermKeyChip("pwd") { runCmd("pwd") }
                TermKeyChip("df -h") { runCmd("df -h") }
                TermKeyChip("color-test", AccentCyan) {
                    runCmd("printf '\\033[1;31mRed \\033[32mGreen \\033[33mYellow \\033[34mBlue \\033[35mMag \\033[36mCyan \\033[38;5;208m256 \\033[38;2;255;100;200mRGB\\033[0m\\n'")
                }
                TermKeyChip("↑") {
                    if (history.isNotEmpty()) {
                        histIdx = (histIdx + 1).coerceAtMost(history.lastIndex)
                        cmd = history[histIdx]
                    }
                }
                TermKeyChip("/") { cmd += "/" }
                TermKeyChip("-") { cmd += "-" }
                TermKeyChip("|") { cmd += " | " }
                TermKeyChip("clear") { lines.clear() }
            }
        }

        // Sleek inline terminal prompt bar (works as BOTH shell command line AND live script STDIN!)
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF12151B))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                when {
                    running -> ">"
                    mode == AccessMode.ROOT -> "#"
                    mode == AccessMode.SHIZUKU -> "S$"
                    else -> "$"
                },
                color = if (running) AccentCyan else AccentEmerald,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.padding(end = 8.dp)
            )
            BasicTextField(
                value = cmd,
                onValueChange = { cmd = it },
                singleLine = true,
                textStyle = TextStyle(
                    color = TERM_FG,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp
                ),
                cursorBrush = SolidColor(AccentCyan),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { runCmd(cmd) }),
                decorationBox = { inner ->
                    if (cmd.isEmpty()) {
                        Text(
                            if (running) "Send input to running script…" else "Enter command…",
                            color = Color(0xFF64748B),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp
                        )
                    }
                    inner()
                },
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { runCmd(cmd) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.AutoMirrored.Outlined.Send, "Send", tint = AccentCyan, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun TermKeyChip(
    label: String,
    tint: Color = Color(0xFFD1D5DB),
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(TERM_KEY_BG)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(label, color = tint, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
    }
}
