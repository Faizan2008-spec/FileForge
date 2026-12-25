package com.faizan.fileforge.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faizan.fileforge.core.AnsiColorParser
import com.faizan.fileforge.core.PrivilegedManager
import com.faizan.fileforge.model.AccessMode
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.AccentEmerald
import com.faizan.fileforge.ui.theme.AccentRose
import com.faizan.fileforge.ui.theme.TopBarBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

@Immutable
private data class TermLine(val text: AnnotatedString, val plain: String)

private val PURE_BLACK = Color(0xFF000000)
private val PURE_WHITE = Color(0xFFFFFFFF)
private val TERM_TEXT = Color(0xFFF0F0F0)

@Composable
fun TerminalScreen(
    initialCwd: String,
    autoRunCommand: Triple<String, AccessMode, Int>? = null,
    onExitTerminal: () -> Unit = {},
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    var mode by remember { mutableStateOf(autoRunCommand?.second ?: AccessMode.LOCAL) }
    var cwd by remember(initialCwd) { mutableStateOf(initialCwd) }
    var cmd by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var fontSizeSp by remember { mutableFloatStateOf(13.5f) }
    var ctrlArmed by remember { mutableStateOf(false) }
    var altArmed by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    var activeProc by remember { mutableStateOf<Process?>(null) }
    var activeStdin by remember { mutableStateOf<OutputStream?>(null) }
    var readerJob by remember { mutableStateOf<Job?>(null) }

    val lines = remember { mutableStateListOf<TermLine>() }
    val history = remember { mutableStateListOf<String>() }
    var histIdx by remember { mutableIntStateOf(-1) }

    val blinkTransition = rememberInfiniteTransition(label = "cursor")
    val cursorAlpha by blinkTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(530), RepeatMode.Reverse),
        label = "cursorAlpha"
    )

    fun appendLine(raw: String, defaultColor: Color = TERM_TEXT, replaceLast: Boolean = false) {
        val parsed = AnsiColorParser.parse(raw, defaultColor)
        val entry = TermLine(parsed, parsed.text)
        if (replaceLast && lines.isNotEmpty()) {
            lines[lines.lastIndex] = entry
        } else {
            lines.add(entry)
            if (lines.size > 2500) lines.removeAt(0)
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
            appendLine("^C", AccentRose)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeStdin?.close() }
            runCatching { activeProc?.destroy() }
            readerJob?.cancel()
        }
    }

    LaunchedEffect(lines.size, cmd) {
        listState.scrollToItem(lines.size)
    }

    LaunchedEffect(Unit) {
        runCatching {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    fun sendToActiveProcess(text: String) {
        val os = activeStdin ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                os.write((text + "\n").toByteArray(Charsets.UTF_8))
                os.flush()
            }
        }
        appendLine(text, TERM_TEXT)
    }

    fun promptText(): String {
        val shortCwd = if (cwd == "/") "/" else cwd
        val sym = when {
            mode == AccessMode.ROOT -> "#"
            mode == AccessMode.SHIZUKU -> "S$"
            else -> "$"
        }
        return "[ $shortCwd ] $sym "
    }

    fun runCmd(input: String, overrideMode: AccessMode? = null) {
        val trimmed = input.trim()
        if (trimmed.isEmpty() && !running) {
            appendLine(promptText(), PURE_WHITE)
            return
        }

        if (trimmed.equals("exit", ignoreCase = true) && running && activeStdin != null) {
            cmd = ""
            sendToActiveProcess(input)
            return
        }
        if (running && activeStdin != null) {
            cmd = ""
            sendToActiveProcess(input)
            return
        }

        val runMode = overrideMode ?: mode
        mode = runMode
        if (trimmed.isNotEmpty()) {
            history.add(0, trimmed)
            if (history.size > 150) history.removeAt(history.lastIndex)
            histIdx = -1
        }
        cmd = ""

        if (trimmed == "clear") {
            lines.clear()
            return
        }
        if (trimmed.equals("exit", ignoreCase = true) && !running) {
            onExitTerminal()
            return
        }

        val sym = when (runMode) {
            AccessMode.ROOT -> "#"
            AccessMode.SHIZUKU -> "S$"
            AccessMode.LOCAL -> "$"
        }
        appendLine("[ $cwd ] $sym $trimmed", PURE_WHITE)

        if (trimmed.startsWith("cd ")) {
            val target = trimmed.removePrefix("cd ").trim().trim('"', '\'')
            val next = if (target.startsWith("/")) File(target) else File(cwd, target)
            cwd = runCatching { next.canonicalPath }.getOrDefault(target)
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
                        val col = if (l.startsWith("ERR:") || l.startsWith("[exit ")) AccentRose else TERM_TEXT
                        appendLine(l, col)
                    }
                }
                running = false
            }
            return
        }

        running = true
        readerJob = scope.launch(Dispatchers.IO) {
            try {
                // Pass command via -c so STDIN stays 100% clean & empty for interactive `read` prompts!
                val fullCmd = "export PATH=\"$binDir:\$PATH\" TERM=xterm-256color COLORTERM=truecolor CLICOLOR=1 CLICOLOR_FORCE=1 FORCE_COLOR=1; " +
                    "cd $qCwd 2>/dev/null; " +
                    "$trimmed; " +
                    "__ff_rc=\$?; " +
                    "if [ \$__ff_rc -ne 0 ]; then echo; echo \"[exit \$__ff_rc]\"; fi; " +
                    "exit \$__ff_rc"

                val pb = if (runMode == AccessMode.ROOT) {
                    ProcessBuilder("su", "-c", fullCmd).redirectErrorStream(true)
                } else {
                    val workDir = File(cwd).takeIf { it.isDirectory } ?: File("/")
                    ProcessBuilder("sh", "-c", fullCmd).directory(workDir).redirectErrorStream(true)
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
                                if (lineBuf.isNotEmpty()) {
                                    val snap = lineBuf.toString()
                                    val rep = overwriteLast
                                    withContext(Dispatchers.Main) {
                                        appendLine(snap, TERM_TEXT, replaceLast = rep)
                                    }
                                    lineBuf.clear()
                                    overwriteLast = true
                                }
                            }
                            '\n' -> {
                                val snap = lineBuf.toString()
                                val rep = overwriteLast
                                val col = if (snap.startsWith("[exit ")) AccentRose else TERM_TEXT
                                withContext(Dispatchers.Main) {
                                    appendLine(snap, col, replaceLast = rep)
                                }
                                lineBuf.clear()
                                overwriteLast = false
                            }
                            else -> lineBuf.append(ch)
                        }
                    }
                    if (lineBuf.isNotEmpty()) {
                        val snap = lineBuf.toString()
                        val rep = overwriteLast
                        withContext(Dispatchers.Main) {
                            appendLine(snap, TERM_TEXT, replaceLast = rep)
                        }
                        overwriteLast = true
                    }
                }
                val exitCode = proc.waitFor()
                if (isActive && lineBuf.isNotEmpty()) {
                    val snap = lineBuf.toString()
                    val rep = overwriteLast
                    withContext(Dispatchers.Main) {
                        appendLine(snap, TERM_TEXT, replaceLast = rep)
                    }
                    lineBuf.clear()
                }
                if (isActive && autoRunCommand != null && trimmed == autoRunCommand.first) {
                    withContext(Dispatchers.Main) {
                        appendLine(
                            "[Done (exit $exitCode) — type exit to return]",
                            if (exitCode == 0) AccentEmerald else AccentRose
                        )
                    }
                }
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

    fun handleTypedChange(newVal: String) {
        if (ctrlArmed && newVal.length > cmd.length) {
            val ch = newVal.last().lowercaseChar()
            ctrlArmed = false
            when (ch) {
                'c' -> killRunning()
                'l' -> lines.clear()
                'd' -> if (running) killRunning() else onExitTerminal()
            }
            return
        }
        if (altArmed) altArmed = false
        cmd = newVal
    }

    // Pure #000000 Termux-identical fullscreen terminal!
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PURE_BLACK)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                focusRequester.requestFocus()
                keyboard?.show()
            }
    ) {
        Column(Modifier.fillMaxSize()) {
            // Terminal output + inline active prompt with blinking white block cursor █
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                itemsIndexed(lines, key = { idx, _ -> idx }, contentType = { _, _ -> "t" }) { _, l ->
                    Text(
                        text = l.text,
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * 1.3f).sp
                    )
                }
                item(key = "__prompt__") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        val activePrompt = if (running) "" else promptText()
                        Text(
                            text = buildAnnotatedString {
                                append(activePrompt)
                                addStyle(SpanStyle(color = PURE_WHITE), 0, activePrompt.length)
                                val start = length
                                append(cmd)
                                addStyle(SpanStyle(color = TERM_TEXT), start, length)
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.3f).sp
                        )
                        // Signature solid blinking white block cursor █
                        Box(
                            modifier = Modifier
                                .alpha(cursorAlpha)
                                .width((fontSizeSp * 0.62f).dp)
                                .height((fontSizeSp * 1.2f).dp)
                                .background(PURE_WHITE)
                        )
                    }
                }
            }

            // Invisible focused input capturing real keyboard typing
            BasicTextField(
                value = cmd,
                onValueChange = ::handleTypedChange,
                singleLine = true,
                textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
                cursorBrush = SolidColor(Color.Transparent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { runCmd(cmd) }),
                modifier = Modifier
                    .size(1.dp)
                    .focusRequester(focusRequester)
            )

            // Exact 2-row Termux-style Extra Keys Bar (Screenshot 2!)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PURE_BLACK)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExtraKey("Esc", Modifier.weight(1f)) {
                        if (running) killRunning() else cmd = ""
                    }
                    ExtraKey("/", Modifier.weight(1f)) { cmd += "/" }
                    ExtraKey("-", Modifier.weight(1f)) { cmd += "-" }
                    ExtraKey("PgUp", Modifier.weight(1f)) {
                        scope.launch {
                            listState.scrollToItem((listState.firstVisibleItemIndex - 15).coerceAtLeast(0))
                        }
                    }
                    ExtraKey("Home", Modifier.weight(1f)) {
                        scope.launch { listState.scrollToItem(0) }
                    }
                    ExtraKey("↑", Modifier.weight(1f)) {
                        if (history.isNotEmpty()) {
                            histIdx = (histIdx + 1).coerceAtMost(history.lastIndex)
                            cmd = history[histIdx]
                        }
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        ExtraKey("≡", Modifier.fillMaxWidth()) { showMenu = true }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            AccessMode.entries.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("Mode: ${m.label}${if (mode == m) " ✓" else ""}") },
                                    onClick = {
                                        showMenu = false
                                        if (m == AccessMode.SHIZUKU && PrivilegedManager.shizukuService == null) {
                                            PrivilegedManager.requestShizukuPermission()
                                        }
                                        mode = m
                                    }
                                )
                            }
                            HorizontalDivider()
                            if (running) {
                                DropdownMenuItem(
                                    text = { Text("Stop running (Ctrl+C)", color = AccentRose) },
                                    onClick = { showMenu = false; killRunning() }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("ANSI Color Test") },
                                onClick = {
                                    showMenu = false
                                    runCmd("printf '\\033[1;31mRed \\033[32mGreen \\033[33mYellow \\033[34mBlue \\033[35mMag \\033[36mCyan \\033[38;5;208m256 \\033[38;2;255;100;200mRGB\\033[0m\\n'")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Font larger (+)") },
                                onClick = { showMenu = false; fontSizeSp = (fontSizeSp + 1f).coerceAtMost(22f) }
                            )
                            DropdownMenuItem(
                                text = { Text("Font smaller (-)") },
                                onClick = { showMenu = false; fontSizeSp = (fontSizeSp - 1f).coerceAtLeast(9f) }
                            )
                            DropdownMenuItem(
                                text = { Text("Copy all output") },
                                onClick = {
                                    showMenu = false
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("terminal", lines.joinToString("\n") { it.plain }))
                                    onToast("Copied terminal output")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Clear screen") },
                                onClick = { showMenu = false; lines.clear() }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Exit terminal") },
                                onClick = { showMenu = false; onExitTerminal() }
                            )
                        }
                    }
                    ExtraKey("End", Modifier.weight(1f)) {
                        scope.launch { listState.scrollToItem(lines.size) }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExtraKey("Tab", Modifier.weight(1f)) { cmd += "\t" }
                    ExtraKey(
                        label = "Ctrl",
                        modifier = Modifier.weight(1f),
                        active = ctrlArmed
                    ) { ctrlArmed = !ctrlArmed }
                    ExtraKey(
                        label = "Alt",
                        modifier = Modifier.weight(1f),
                        active = altArmed
                    ) { altArmed = !altArmed }
                    ExtraKey("PgDn", Modifier.weight(1f)) {
                        scope.launch {
                            listState.scrollToItem((listState.firstVisibleItemIndex + 15).coerceAtMost(lines.size))
                        }
                    }
                    ExtraKey("←", Modifier.weight(1f)) {
                        if (cmd.isNotEmpty()) cmd = cmd.dropLast(1)
                    }
                    ExtraKey("↓", Modifier.weight(1f)) {
                        if (histIdx > 0) {
                            histIdx--
                            cmd = history[histIdx]
                        } else {
                            histIdx = -1
                            cmd = ""
                        }
                    }
                    ExtraKey("→", Modifier.weight(1f)) { runCmd(cmd) }
                    ExtraKey("⇄", Modifier.weight(1f)) {
                        focusRequester.requestFocus()
                        keyboard?.show()
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtraKey(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) TopBarBlue.copy(alpha = 0.35f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) AccentCyan else PURE_WHITE,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
