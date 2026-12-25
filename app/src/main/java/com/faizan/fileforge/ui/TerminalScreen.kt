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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faizan.fileforge.core.PrivilegedManager
import com.faizan.fileforge.model.AccessMode
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.AccentEmerald
import com.faizan.fileforge.ui.theme.AccentRose
import com.faizan.fileforge.ui.theme.SlateBg
import com.faizan.fileforge.ui.theme.SlateCard
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class TermLine(val text: String, val color: Color)

@Composable
fun TerminalScreen(
    initialCwd: String,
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
            TermLine("FileForge Shell ready. Switch mode: Local / Root / Shizuku.", AccentCyan)
        )
    }
    val history = remember { mutableStateListOf<String>() }
    var histIdx by remember { mutableIntStateOf(-1) }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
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
        lines.add(TermLine("[$cwd] $prompt $trimmed", AccentEmerald))

        if (trimmed.startsWith("cd ")) {
            val target = trimmed.removePrefix("cd ").trim().trim('"', '\'')
            val next = if (target.startsWith("/")) File(target) else File(cwd, target)
            cwd = runCatching { next.canonicalPath }.getOrDefault(target)
            lines.add(TermLine("cwd → $cwd", AccentCyan))
            return
        }

        scope.launch {
            running = true
            val output = withContext(Dispatchers.IO) {
                runCatching {
                    when (mode) {
                        AccessMode.LOCAL -> {
                            val dir = File(cwd).takeIf { it.isDirectory } ?: File("/")
                            val p = ProcessBuilder("sh", "-c", trimmed)
                                .directory(dir)
                                .redirectErrorStream(true)
                                .start()
                            val text = p.inputStream.bufferedReader().readText()
                            val code = p.waitFor()
                            if (code == 0) text else "$text\n[exit $code]"
                        }
                        AccessMode.ROOT -> {
                            val qCwd = "'" + cwd.replace("'", "'\\''") + "'"
                            val res = Shell.cmd("cd $qCwd 2>/dev/null; $trimmed").exec()
                            val out = (res.out + res.err).joinToString("\n")
                            if (res.isSuccess) out else "$out\n[exit ${res.code}]"
                        }
                        AccessMode.SHIZUKU -> {
                            val svc = PrivilegedManager.shizukuService
                                ?: return@runCatching "ERR: Shizuku service not connected"
                            svc.execCommand(trimmed, cwd)
                        }
                    }
                }.getOrElse { "ERR: ${it.message}" }
            }
            if (output.isNotBlank()) {
                output.lines().take(500).forEach { l ->
                    val col = if (l.startsWith("ERR:") || l.startsWith("[exit ")) AccentRose else Color(0xFFE2E8F0)
                    lines.add(TermLine(l, col))
                }
            }
            running = false
        }
    }

    Column(Modifier.fillMaxSize().background(SlateBg)) {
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
                    cm.setPrimaryClip(ClipData.newPlainText("shell", lines.joinToString("\n") { it.text }))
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
            items(lines) { l ->
                Text(
                    l.text,
                    color = l.color,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }

        // Quick command chips
        Row(
            Modifier
                .fillMaxWidth()
                .background(SlateCard)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("ls -la", "pwd", "id", "uname -a", "df -h", "getprop ro.build.version.release", "clear").forEach { quick ->
                FilterChip(selected = false, onClick = { runCmd(quick) }, label = { Text(quick, fontSize = 11.sp) })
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
