package com.faizan.fileforge.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faizan.fileforge.model.Formatters
import com.faizan.fileforge.ui.theme.AccentAmber
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.AccentEmerald
import com.faizan.fileforge.ui.theme.DarkBg
import com.faizan.fileforge.ui.theme.DarkDivider
import com.faizan.fileforge.ui.theme.FolderBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale

private const val BYTES_PER_ROW = 8
private const val MAX_EDIT_BYTES = 2_000_000 // 2 MB cap for smooth in-memory editing

@Composable
fun HexEditorScreen(
    filePath: String?,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var data by remember { mutableStateOf(ByteArray(0)) }
    var fileSize by remember { mutableStateOf(0L) }
    var truncated by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var dirty by remember { mutableStateOf(false) }
    var editByteIdx by remember { mutableStateOf<Int?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var version by remember { mutableStateOf(0) }

    LaunchedEffect(filePath) {
        if (filePath.isNullOrBlank()) return@LaunchedEffect
        loading = true
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val f = File(filePath)
                if (!f.exists()) throw IllegalStateException("File not found")
                val len = f.length()
                val readLen = minOf(len, MAX_EDIT_BYTES.toLong()).toInt()
                val buf = ByteArray(readLen)
                RandomAccessFile(f, "r").use { raf -> raf.readFully(buf) }
                Triple(buf, len, len > MAX_EDIT_BYTES)
            }
        }
        res.onSuccess { (buf, len, isTrunc) ->
            data = buf
            fileSize = len
            truncated = isTrunc
            dirty = false
            version++
        }.onFailure {
            onToast("Hex load failed: ${it.message}")
        }
        loading = false
    }

    if (filePath.isNullOrBlank()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Long-press any file → Hex editor", style = MaterialTheme.typography.bodySmall)
        }
        return
    }

    val rowCount = remember(data.size, version) {
        (data.size + BYTES_PER_ROW - 1) / BYTES_PER_ROW
    }

    Column(Modifier.fillMaxSize().background(DarkBg)) {
        Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        filePath.substringAfterLast('/') + if (dirty) " *" else "",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${Formatters.size(fileSize)}${if (truncated) " (showing first 2 MB)" else ""} • Tap byte to edit",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(onClick = { showSearch = !showSearch }) {
                    Icon(Icons.Outlined.Search, "Search")
                }
                IconButton(
                    enabled = dirty && !truncated,
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    File(filePath).writeBytes(data)
                                    true
                                }.getOrDefault(false)
                            }
                            if (ok) {
                                dirty = false
                                onToast("Saved hex changes")
                            } else {
                                onToast("Save failed")
                            }
                        }
                    }
                ) {
                    Icon(Icons.Outlined.Save, "Save", tint = if (dirty) FolderBlue else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (showSearch) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Hex (e.g. 50 4B) or ASCII text") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    val q = searchQuery.trim()
                    if (q.isEmpty()) return@Button
                    val needle = runCatching {
                        val cleaned = q.replace(" ", "")
                        if (cleaned.length % 2 == 0 && cleaned.matches(Regex("[0-9a-fA-F]+"))) {
                            ByteArray(cleaned.length / 2) { i ->
                                cleaned.substring(i * 2, i * 2 + 2).toInt(16).toByte()
                            }
                        } else q.toByteArray(Charsets.UTF_8)
                    }.getOrNull() ?: return@Button

                    var found = -1
                    for (i in 0..(data.size - needle.size)) {
                        var match = true
                        for (j in needle.indices) {
                            if (data[i + j] != needle[j]) { match = false; break }
                        }
                        if (match) { found = i; break }
                    }
                    if (found >= 0) {
                        scope.launch { listState.scrollToItem(found / BYTES_PER_ROW) }
                        onToast("Found at 0x${found.toString(16).uppercase(Locale.US)}")
                    } else {
                        onToast("Pattern not found")
                    }
                }) { Text("Find") }
            }
        }

        // Column header
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF1F2227))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("OFFSET", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = AccentCyan, modifier = Modifier.width(68.dp))
            Text("00 01 02 03 04 05 06 07", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = AccentCyan, modifier = Modifier.weight(1f))
            Text("ASCII", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = AccentCyan, modifier = Modifier.width(68.dp))
        }
        HorizontalDivider(color = DarkDivider, thickness = 0.5.dp)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState())
        ) {
            items(count = rowCount, key = { it }, contentType = { "hex_row" }) { rowIdx ->
                val baseOff = rowIdx * BYTES_PER_ROW
                val endOff = minOf(baseOff + BYTES_PER_ROW, data.size)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        String.format(Locale.US, "%08X", baseOff),
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = AccentAmber,
                        modifier = Modifier.width(68.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.width(205.dp)) {
                        for (i in baseOff until endOff) {
                            val b = data[i].toInt() and 0xFF
                            Text(
                                String.format(Locale.US, "%02X", b),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (b == 0) Color(0xFF64748B) else Color(0xFFE5E7EB),
                                fontWeight = FontWeight.Normal,
                                modifier = Modifier.clickable(enabled = !truncated) { editByteIdx = i }
                            )
                        }
                    }
                    val ascii = buildString {
                        for (i in baseOff until endOff) {
                            val c = data[i].toInt() and 0xFF
                            append(if (c in 32..126) c.toChar() else '.')
                        }
                    }
                    Text(
                        ascii,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = AccentEmerald,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
    }

    editByteIdx?.let { idx ->
        val curHex = String.format(Locale.US, "%02X", data[idx].toInt() and 0xFF)
        var input by remember(idx) { mutableStateOf(curHex) }
        AlertDialog(
            onDismissRequest = { editByteIdx = null },
            title = { Text("Edit byte @ 0x${idx.toString(16).uppercase(Locale.US)}") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { if (it.length <= 2) input = it.uppercase(Locale.US) },
                    label = { Text("Hex (00 - FF)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = input.toIntOrNull(16)
                    if (parsed != null && parsed in 0..255) {
                        val copy = data.copyOf()
                        copy[idx] = parsed.toByte()
                        data = copy
                        dirty = true
                        version++
                        editByteIdx = null
                    } else {
                        onToast("Enter valid hex 00–FF")
                    }
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { editByteIdx = null }) { Text("Cancel") } }
        )
    }
}
