package com.faizan.fileforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.WrapText
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faizan.fileforge.core.StorageBackend
import com.faizan.fileforge.core.SyntaxHighlighter
import com.faizan.fileforge.model.AccessMode
import com.faizan.fileforge.ui.theme.AccentAmber
import com.faizan.fileforge.ui.theme.AccentCyan
import com.faizan.fileforge.ui.theme.AccentEmerald
import com.faizan.fileforge.ui.theme.AccentRose
import com.faizan.fileforge.ui.theme.SlateBg
import com.faizan.fileforge.ui.theme.SlateCard
import com.faizan.fileforge.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun EditorScreen(
    target: Pair<String, AccessMode>?,
    onPickNew: () -> Unit,
    onRunScript: (String, AccessMode) -> Unit = { _, _ -> },
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isTruncated by remember { mutableStateOf(false) }
    var dirty by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    var wordWrap by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var reloadSeq by remember { mutableIntStateOf(0) }
    val undoStack = remember { mutableStateListOf<String>() }
    val redoStack = remember { mutableStateListOf<String>() }

    val filePath = target?.first
    val mode = target?.second ?: AccessMode.LOCAL
    val ext = filePath?.substringAfterLast('.', "").orEmpty().lowercase(Locale.ROOT)
    val isScript = ext in setOf("sh", "bash", "zsh")

    LaunchedEffect(target, reloadSeq) {
        if (target == null) return@LaunchedEffect
        loading = true
        loadError = null
        StorageBackend.readText(target.first, target.second)
            .onSuccess { (content, trunc) ->
                text = content
                isTruncated = trunc
                dirty = false
                undoStack.clear()
                redoStack.clear()
            }
            .onFailure {
                loadError = it.message ?: "Failed to read file"
                onToast("Open failed: ${it.message}")
            }
        loading = false
    }

    // Fast 120fps highlighting: disable live regex coloring on huge files (> 35 KB) so typing never lags
    val useHighlight = text.length <= 35_000
    val highlightTransform = remember(ext, useHighlight) {
        if (!useHighlight) VisualTransformation.None
        else VisualTransformation { annotated ->
            TransformedText(SyntaxHighlighter.highlight(annotated.text, ext), OffsetMapping.Identity)
        }
    }

    Column(Modifier.fillMaxSize().background(SlateBg)) {
        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPickNew) {
                    Icon(Icons.Outlined.FolderOpen, "Open file")
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        filePath?.substringAfterLast('/')?.let { if (dirty) "$it *" else it } ?: "Code Editor",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (filePath != null) "${mode.label} • ${text.count { it == '\n' } + 1} lines • ${text.length} chars" else "Tap a text/code file in Files",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1
                    )
                }
                if (isScript && filePath != null) {
                    IconButton(onClick = { onRunScript(filePath, mode) }) {
                        Icon(Icons.Outlined.PlayArrow, "Run script", tint = AccentEmerald)
                    }
                }
                IconButton(onClick = { wordWrap = !wordWrap }) {
                    Icon(
                        Icons.Outlined.WrapText,
                        "Word wrap",
                        tint = if (wordWrap) AccentCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = {
                    if (undoStack.isNotEmpty()) {
                        redoStack.add(text)
                        text = undoStack.removeAt(undoStack.lastIndex)
                        dirty = true
                    }
                }, modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.Undo, "Undo", modifier = Modifier.size(20.dp)) }
                IconButton(onClick = {
                    if (redoStack.isNotEmpty()) {
                        undoStack.add(text)
                        text = redoStack.removeAt(redoStack.lastIndex)
                        dirty = true
                    }
                }, modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.Redo, "Redo", modifier = Modifier.size(20.dp)) }
                IconButton(onClick = { showFind = !showFind }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.FindReplace, "Find & Replace", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    enabled = filePath != null && !isTruncated,
                    onClick = {
                        val p = filePath ?: return@IconButton
                        scope.launch {
                            StorageBackend.writeText(p, text, mode)
                                .onSuccess { dirty = false; onToast("Saved ${p.substringAfterLast('/')}") }
                                .onFailure { onToast("Save failed: ${it.message}") }
                        }
                    }
                ) { Icon(Icons.Outlined.Save, "Save", tint = if (dirty && !isTruncated) AccentCyan else MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (isTruncated) {
            Text(
                "Large file preview (truncated at 8 MB) — saving disabled to protect file integrity.",
                color = AccentAmber,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().background(Color(0xFF3A2F18)).padding(horizontal = 12.dp, vertical = 6.dp)
            )
        } else if (!useHighlight && filePath != null) {
            Text(
                "Plain-text fast mode active (>35 KB) for smooth 120fps editing.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.5.sp,
                modifier = Modifier.fillMaxWidth().background(SlateCard).padding(horizontal = 12.dp, vertical = 3.dp)
            )
        }

        if (showFind) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(SlateCard)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = findQuery,
                    onValueChange = { findQuery = it },
                    placeholder = { Text("Find") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = replaceQuery,
                    onValueChange = { replaceQuery = it },
                    placeholder = { Text("Replace") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    if (findQuery.isNotEmpty()) {
                        val count = text.split(findQuery).size - 1
                        if (count > 0) {
                            if (text.length < 300_000) undoStack.add(text)
                            redoStack.clear()
                            text = text.replace(findQuery, replaceQuery)
                            dirty = true
                        }
                        onToast("Replaced $count occurrence(s)")
                    }
                }) { Text("All") }
            }
        }

        if (filePath == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No file open", style = MaterialTheme.typography.titleMedium)
                    Text("Open any code, XML, JSON, Smali, or .sh script from Files", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onPickNew, modifier = Modifier.padding(top = 12.dp)) {
                        Text("Browse Files")
                    }
                }
            }
        } else if (loadError != null) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Unable to open file", style = MaterialTheme.typography.titleMedium, color = AccentRose)
                    Text(loadError.orEmpty(), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    OutlinedButton(onClick = { reloadSeq++ }) { Text("Retry") }
                }
            }
        } else {
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            val lineCount = remember(text) { text.count { it == '\n' } + 1 }
            // Cap visible gutter string for super huge files so layout never stalls
            val gutter = remember(lineCount) {
                val cap = minOf(lineCount, 4000)
                buildString {
                    for (i in 1..cap) {
                        append(i)
                        if (i < cap) append('\n')
                    }
                    if (lineCount > cap) append("\n…")
                }
            }

            Row(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(vScroll)
                    .padding(vertical = 8.dp)
            ) {
                Text(
                    text = gutter,
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = TextSecondary
                    ),
                    modifier = Modifier
                        .background(SlateCard)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
                Spacer(Modifier.width(8.dp))
                val fieldMod = if (wordWrap) {
                    Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 600.dp)
                        .padding(end = 12.dp, top = 2.dp, bottom = 180.dp)
                } else {
                    Modifier
                        .weight(1f)
                        .horizontalScroll(hScroll)
                        .defaultMinSize(minWidth = 800.dp, minHeight = 600.dp)
                        .padding(end = 24.dp, top = 2.dp, bottom = 180.dp)
                }
                BasicTextField(
                    value = text,
                    onValueChange = { updated ->
                        if (updated != text) {
                            if (text.length < 300_000) {
                                if (undoStack.size > 30) undoStack.removeAt(0)
                                undoStack.add(text)
                                redoStack.clear()
                            }
                            text = updated
                            dirty = true
                        }
                    },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    ),
                    cursorBrush = SolidColor(AccentCyan),
                    visualTransformation = highlightTransform,
                    modifier = fieldMod
                )
            }
        }
    }
}
